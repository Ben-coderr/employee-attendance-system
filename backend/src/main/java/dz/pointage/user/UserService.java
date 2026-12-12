package dz.pointage.user;

import dz.pointage.audit.AuditService;
import dz.pointage.common.ApiException;
import dz.pointage.common.PageResponse;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.AuthService;
import dz.pointage.security.CryptoService;
import dz.pointage.security.CurrentUser;
import dz.pointage.security.Role;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** User accounts, roles and access rights (IT administrator). */
@Service
public class UserService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final CryptoService crypto;
    private final AuditService audit;

    public UserService(JdbcTemplate jdbc, PasswordEncoder encoder, CryptoService crypto, AuditService audit) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.crypto = crypto;
        this.audit = audit;
    }

    public record UserView(long userId, String username, String email, String role, String roleLabel, String employeeId,
                           String employeeName, String departmentName, boolean active, boolean locked,
                           boolean mustChangePassword, int failedAttempts, LocalDateTime lastLoginAt, LocalDateTime createdAt) {}

    public record RoleView(String code, String label, String description, long users) {}

    public record UserInput(String username, String email, String role, String employeeId, String password) {}

    /** Returned once: the temporary password is never stored in clear and cannot be shown again. */
    public record CreatedUser(UserView user, String temporaryPassword) {}

    private static final String SELECT = """
            SELECT u.*, r.label AS role_label, e.full_name, d.name AS department_name
            FROM user_accounts u
            JOIN roles r ON r.role_code = u.role_code
            LEFT JOIN employees e ON e.employee_id = u.employee_id
            LEFT JOIN departments d ON d.department_id = e.department_id
            """;

    private static final RowMapper<UserView> MAPPER = (rs, i) -> new UserView(rs.getLong("user_id"), rs.getString("username"),
            rs.getString("email"), rs.getString("role_code"), rs.getString("role_label"), rs.getString("employee_id"),
            rs.getString("full_name"), rs.getString("department_name"), rs.getBoolean("active"),
            rs.getTimestamp("locked_until") != null && rs.getTimestamp("locked_until").toLocalDateTime().isAfter(LocalDateTime.now()),
            rs.getBoolean("must_change_password"), rs.getInt("failed_attempts"),
            rs.getTimestamp("last_login_at") == null ? null : rs.getTimestamp("last_login_at").toLocalDateTime(),
            rs.getTimestamp("created_at").toLocalDateTime());

    public PageResponse<UserView> search(String q, String role, Boolean active, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (role != null && !role.isBlank()) { where.append(" AND u.role_code = ?"); args.add(role); }
        if (active != null) { where.append(" AND u.active = ?"); args.add(active); }
        if (q != null && !q.isBlank()) {
            where.append(" AND (u.username LIKE ? OR u.email LIKE ? OR e.full_name LIKE ? OR u.employee_id LIKE ?)");
            for (int i = 0; i < 4; i++) args.add("%" + q.trim() + "%");
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM user_accounts u LEFT JOIN employees e ON e.employee_id = u.employee_id"
                + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add(page * size);
        return new PageResponse<>(jdbc.query(SELECT + where + " ORDER BY u.username LIMIT ? OFFSET ?", MAPPER, pageArgs.toArray()),
                page, size, total == null ? 0 : total);
    }

    public UserView get(long id) {
        return jdbc.query(SELECT + " WHERE u.user_id = ?", MAPPER, id).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("User"));
    }

    public List<RoleView> roles() {
        return jdbc.query("""
                SELECT r.role_code, r.label, r.description, (SELECT COUNT(*) FROM user_accounts u WHERE u.role_code = r.role_code)
                FROM roles r ORDER BY FIELD(r.role_code,'EMPLOYEE','DEPT_MANAGER','HR_ASSISTANT','HR_MANAGER','IT_ADMIN','MANAGEMENT')""",
                (rs, i) -> new RoleView(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4)));
    }

    @Transactional
    public CreatedUser create(UserInput in) {
        String username = in.username() == null ? "" : in.username().trim().toLowerCase();
        if (!username.matches("^[a-z0-9._-]{3,50}$")) {
            throw ApiException.badRequest("BAD_USERNAME", "Username: 3–50 lowercase letters, digits, dot, dash or underscore");
        }
        Role role = parseRole(in.role());
        String employeeId = blankToNull(in.employeeId());
        if (employeeId != null) employeeId = employeeId.toUpperCase();
        if (role == Role.EMPLOYEE || role == Role.DEPT_MANAGER) {
            if (employeeId == null) throw ApiException.badRequest("EMPLOYEE_REQUIRED", "This role needs a linked employee");
        }
        checkEmployee(employeeId);
        String temp = in.password() == null || in.password().isBlank() ? crypto.temporaryPassword() : in.password();
        AuthService.checkPasswordPolicy(temp, username);
        jdbc.update("""
                INSERT INTO user_accounts (username, email, password_hash, role_code, employee_id, must_change_password)
                VALUES (?, ?, ?, ?, ?, TRUE)""", username, blankToNull(in.email()), encoder.encode(temp), role.name(), employeeId);
        long id = jdbc.queryForObject("SELECT user_id FROM user_accounts WHERE username = ?", Long.class, username);
        audit.log("USER_CREATED", "USER", id, username + " role=" + role + (employeeId == null ? "" : " employee=" + employeeId));
        return new CreatedUser(get(id), temp);
    }

    @Transactional
    public UserView update(long id, UserInput in) {
        AppUserDetails me = CurrentUser.get();
        UserView old = get(id);
        Role role = in.role() == null ? Role.valueOf(old.role()) : parseRole(in.role());
        if (id == me.userId() && !role.name().equals(old.role())) {
            throw ApiException.badRequest("SELF_ROLE_CHANGE", "You cannot change your own role");
        }
        String employeeId = in.employeeId() == null ? old.employeeId() : blankToNull(in.employeeId());
        if (employeeId != null) employeeId = employeeId.toUpperCase();
        if ((role == Role.EMPLOYEE || role == Role.DEPT_MANAGER) && employeeId == null) {
            throw ApiException.badRequest("EMPLOYEE_REQUIRED", "This role needs a linked employee");
        }
        if (employeeId != null && !employeeId.equals(old.employeeId())) checkEmployee(employeeId);
        String email = in.email() == null ? old.email() : blankToNull(in.email());
        jdbc.update("UPDATE user_accounts SET role_code = ?, employee_id = ?, email = ? WHERE user_id = ?",
                role.name(), employeeId, email, id);
        if (!role.name().equals(old.role())) {
            audit.log("ROLE_CHANGED", "USER", id, old.username() + ": " + old.role() + " -> " + role);
        }
        if (employeeId != null && !employeeId.equals(old.employeeId()) || employeeId == null && old.employeeId() != null) {
            audit.log("USER_UPDATED", "USER", id, "employee link " + old.employeeId() + " -> " + employeeId);
        }
        if (email != null && !email.equals(old.email())) audit.log("USER_UPDATED", "USER", id, "email changed");
        return get(id);
    }

    @Transactional
    public UserView setActive(long id, boolean active) {
        if (id == CurrentUser.get().userId() && !active) throw ApiException.badRequest("SELF_DEACTIVATION", "You cannot deactivate your own account");
        UserView u = get(id);
        jdbc.update("UPDATE user_accounts SET active = ? WHERE user_id = ?", active, id);
        if (!active) jdbc.update("DELETE FROM persistent_logins WHERE username = ?", u.username());
        audit.log(active ? "USER_ACTIVATED" : "USER_DEACTIVATED", "USER", id, u.username());
        return get(id);
    }

    @Transactional
    public UserView unlock(long id) {
        UserView u = get(id);
        jdbc.update("UPDATE user_accounts SET locked_until = NULL, failed_attempts = 0 WHERE user_id = ?", id);
        audit.log("USER_UNLOCKED", "USER", id, u.username());
        return get(id);
    }

    @Transactional
    public CreatedUser resetPassword(long id) {
        UserView u = get(id);
        String temp = crypto.temporaryPassword();
        jdbc.update("UPDATE user_accounts SET password_hash = ?, must_change_password = TRUE, failed_attempts = 0, locked_until = NULL WHERE user_id = ?",
                encoder.encode(temp), id);
        jdbc.update("DELETE FROM persistent_logins WHERE username = ?", u.username());
        audit.log("PASSWORD_RESET", "USER", id, u.username() + " (temporary password issued)");
        return new CreatedUser(get(id), temp);
    }

    /** System activity for the IT dashboard. */
    public Map<String, Object> activity() {
        return jdbc.queryForMap("""
                SELECT (SELECT COUNT(*) FROM user_accounts) AS totalUsers,
                       (SELECT COUNT(*) FROM user_accounts WHERE active = TRUE) AS activeUsers,
                       (SELECT COUNT(*) FROM user_accounts WHERE locked_until > NOW()) AS lockedUsers,
                       (SELECT COUNT(*) FROM audit_logs WHERE action = 'LOGIN_SUCCESS' AND occurred_at >= NOW() - INTERVAL 1 DAY) AS logins24h,
                       (SELECT COUNT(*) FROM audit_logs WHERE action IN ('LOGIN_FAILURE','LOGIN_LOCKED') AND occurred_at >= NOW() - INTERVAL 1 DAY) AS failedLogins24h,
                       (SELECT COUNT(*) FROM audit_logs WHERE action = 'CHECKIN_REJECTED' AND occurred_at >= NOW() - INTERVAL 7 DAY) AS rejectedCheckins7d,
                       (SELECT COUNT(*) FROM workstations WHERE active = TRUE) AS activeWorkstations""");
    }

    private void checkEmployee(String employeeId) {
        if (employeeId == null) return;
        Integer e = jdbc.queryForObject("SELECT COUNT(*) FROM employees WHERE employee_id = ?", Integer.class, employeeId);
        if (e == null || e == 0) throw ApiException.badRequest("UNKNOWN_EMPLOYEE", "Employee " + employeeId + " does not exist");
        Integer taken = jdbc.queryForObject("SELECT COUNT(*) FROM user_accounts WHERE employee_id = ?", Integer.class, employeeId);
        if (taken != null && taken > 0) throw ApiException.conflict("EMPLOYEE_HAS_ACCOUNT", "Employee " + employeeId + " already has an account");
    }

    private static Role parseRole(String r) {
        try {
            return Role.valueOf(r);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw ApiException.badRequest("BAD_ROLE", "Unknown role");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
