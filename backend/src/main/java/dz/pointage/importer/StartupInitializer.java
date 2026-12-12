package dz.pointage.importer;

import dz.pointage.audit.AuditService;
import dz.pointage.config.AppProperties;
import dz.pointage.security.AuthService;
import dz.pointage.security.Role;
import dz.pointage.settings.SettingsService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * First start of a new installation:
 * <ol>
 *   <li>records the go-live date (the day-close job never touches earlier days);</li>
 *   <li>imports the initial workbook when the database is empty (APP_INITIAL_DATASET);</li>
 *   <li>creates the "admin" IT account when APP_ADMIN_PASSWORD is set and no IT administrator exists;</li>
 *   <li>classroom demo only (APP_DEMO_ACCOUNTS=true): one account per employee, plus "management", and one
 *       department manager per department. Passwords are BCrypt-hashed; none is stored in clear.</li>
 * </ol>
 */
@Component
@Order(1)
public class StartupInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(StartupInitializer.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ExcelImportService importer;
    private final SettingsService settings;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final AppProperties props;
    private final Clock clock;

    public StartupInitializer(JdbcTemplate jdbc, TransactionTemplate tx, ExcelImportService importer, SettingsService settings,
                              PasswordEncoder encoder, AuditService audit, AppProperties props, Clock clock) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.importer = importer;
        this.settings = settings;
        this.encoder = encoder;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (settings.get(SettingsService.LIVE_SINCE).isBlank()) {
            settings.setInternal(SettingsService.LIVE_SINCE, LocalDate.now(clock).toString(), "system");
            log.info("System live since {}", LocalDate.now(clock));
        }
        importInitialDataset();
        createAdmin();
        if (props.demo().createAccounts()) createDemoAccounts();
    }

    private void importInitialDataset() throws IOException {
        String file = props.dataset().initialFile();
        if (file == null || file.isBlank() || importer.hasCompletedImport()) return;
        Integer employees = jdbc.queryForObject("SELECT COUNT(*) FROM employees", Integer.class);
        if (employees != null && employees > 0) return;
        Path p = Path.of(file);
        if (!Files.isRegularFile(p)) {
            log.warn("Initial dataset {} not found: skipped", p.toAbsolutePath());
            return;
        }
        log.info("Importing initial dataset {}", p.toAbsolutePath());
        var r = importer.importWorkbook(Files.readAllBytes(p), p.getFileName().toString(), false);
        log.info("Initial import: {} — {}", r.status(), r.message());
    }

    private void createAdmin() {
        String pwd = props.security().adminInitialPassword();
        Integer admins = jdbc.queryForObject("SELECT COUNT(*) FROM user_accounts WHERE role_code = 'IT_ADMIN'", Integer.class);
        Integer named = jdbc.queryForObject("SELECT COUNT(*) FROM user_accounts WHERE username = 'admin'", Integer.class);
        if (pwd == null || pwd.isBlank() || (named != null && named > 0)) return;
        if (admins != null && admins > 0 && !props.demo().createAccounts()) return;
        try {
            AuthService.checkPasswordPolicy(pwd, "admin");
        } catch (dz.pointage.common.ApiException e) {
            log.error("APP_ADMIN_PASSWORD rejected: {}. The 'admin' account was not created.", e.getMessage());
            return;
        }
        jdbc.update("INSERT INTO user_accounts (username, password_hash, role_code, must_change_password) VALUES ('admin', ?, 'IT_ADMIN', ?)",
                encoder.encode(pwd), !props.demo().createAccounts());
        audit.logAs(null, "system", "USER_CREATED", "USER", "admin", "initial IT administrator account", null);
        log.info("Created IT administrator account 'admin'");
    }

    private void createDemoAccounts() {
        String pwd = props.demo().initialPassword();
        if (pwd == null || pwd.isBlank()) {
            log.warn("APP_DEMO_ACCOUNTS is true but DEMO_INITIAL_PASSWORD is empty: no demo accounts created");
            return;
        }
        try {
            AuthService.checkPasswordPolicy(pwd, null);
        } catch (dz.pointage.common.ApiException e) {
            log.error("DEMO_INITIAL_PASSWORD rejected: {}. No demo accounts created.", e.getMessage());
            return;
        }
        List<Map<String, Object>> emps = jdbc.queryForList("""
                SELECT e.employee_id, e.job_title, e.department_id, e.hire_date FROM employees e
                WHERE e.status = 'ACTIVE' AND NOT EXISTS (SELECT 1 FROM user_accounts u WHERE u.employee_id = e.employee_id)
                ORDER BY e.employee_id""");
        if (emps.isEmpty() && accountExists("management")) return;
        boolean force = props.demo().forcePasswordChange();

        Map<String, String> roles = new HashMap<>();
        for (Map<String, Object> e : emps) roles.put((String) e.get("employee_id"), Role.fromJobTitle((String) e.get("job_title")).name());
        Map<String, String> managers = chooseDepartmentManagers(roles);
        managers.values().forEach(id -> { if (roles.containsKey(id)) roles.put(id, Role.DEPT_MANAGER.name()); });

        log.info("Creating {} demo accounts (BCrypt)...", emps.size());
        Map<String, String> hashes = new ConcurrentHashMap<>();
        emps.parallelStream().forEach(e -> hashes.put((String) e.get("employee_id"), encoder.encode(pwd)));
        tx.executeWithoutResult(s -> {
            for (Map<String, Object> e : emps) {
                String id = (String) e.get("employee_id");
                jdbc.update("INSERT INTO user_accounts (username, password_hash, role_code, employee_id, must_change_password) VALUES (?, ?, ?, ?, ?)",
                        id.toLowerCase(Locale.ROOT), hashes.get(id), roles.get(id), id, force);
            }
            managers.forEach((dept, emp) -> jdbc.update(
                    "UPDATE departments SET manager_employee_id = ? WHERE department_id = ? AND manager_employee_id IS NULL", emp, dept));
            if (!accountExists("management")) {
                jdbc.update("INSERT INTO user_accounts (username, password_hash, role_code, must_change_password) VALUES ('management', ?, 'MANAGEMENT', ?)",
                        encoder.encode(pwd), force);
            }
        });
        audit.logAs(null, "system", "USER_CREATED", "USER", null, "classroom demo accounts: " + emps.size()
                + " employee accounts + management; department managers: " + managers, null);
        log.info("Demo accounts ready. Department managers: {}", managers);
    }

    /**
     * Proposed rule (documented): per department, the earliest-hired active employee whose title contains
     * Manager, Supervisor or Team Leader; otherwise the earliest-hired employee holding a plain EMPLOYEE role.
     */
    private Map<String, String> chooseDepartmentManagers(Map<String, String> roles) {
        Map<String, String> out = new HashMap<>();
        Set<String> withManager = new HashSet<>(jdbc.queryForList(
                "SELECT department_id FROM departments WHERE manager_employee_id IS NOT NULL", String.class));
        List<Map<String, Object>> all = jdbc.queryForList("""
                SELECT employee_id, department_id, job_title FROM employees WHERE status = 'ACTIVE' ORDER BY hire_date, employee_id""");
        Map<String, List<Map<String, Object>>> byDept = new HashMap<>();
        for (Map<String, Object> e : all) byDept.computeIfAbsent((String) e.get("department_id"), k -> new ArrayList<>()).add(e);
        byDept.forEach((dept, list) -> {
            if (withManager.contains(dept)) return;
            String chosen = null;
            for (Map<String, Object> e : list) {
                String t = ((String) e.get("job_title")).toLowerCase(Locale.ROOT);
                String id = (String) e.get("employee_id");
                if ((t.contains("manager") || t.contains("supervisor") || t.contains("team leader"))
                        && Role.EMPLOYEE.name().equals(roles.get(id))) { chosen = id; break; }
            }
            if (chosen == null) {
                for (Map<String, Object> e : list) {
                    String id = (String) e.get("employee_id");
                    if (Role.EMPLOYEE.name().equals(roles.get(id))) { chosen = id; break; }
                }
            }
            if (chosen != null) out.put(dept, chosen);
        });
        return out;
    }

    private boolean accountExists(String username) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM user_accounts WHERE username = ?", Integer.class, username);
        return n != null && n > 0;
    }
}
