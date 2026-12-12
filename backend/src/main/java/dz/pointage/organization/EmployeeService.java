package dz.pointage.organization;

import dz.pointage.attendance.AttendanceQueryService;
import dz.pointage.attendance.AttendanceRecordView;
import dz.pointage.audit.AuditService;
import dz.pointage.common.ApiException;
import dz.pointage.common.PageResponse;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.CryptoService;
import dz.pointage.security.CurrentUser;
import dz.pointage.security.Role;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Employee management (HR Manager), read access for HR, management and department managers. */
@Service
public class EmployeeService {
    static final Set<String> EMPLOYMENT_TYPES = Set.of("Permanent", "Fixed-term", "Part-time", "Intern", "Contractor");

    private final JdbcTemplate jdbc;
    private final CryptoService crypto;
    private final AuditService audit;
    private final AttendanceQueryService attendance;

    public EmployeeService(JdbcTemplate jdbc, CryptoService crypto, AuditService audit, AttendanceQueryService attendance) {
        this.jdbc = jdbc;
        this.crypto = crypto;
        this.audit = audit;
        this.attendance = attendance;
    }

    public record EmployeeView(String employeeId, String fullName, String departmentId, String departmentName,
                               String jobTitle, String employmentType, String scheduleId, String scheduleName,
                               LocalTime scheduleStart, LocalTime scheduleEnd, LocalDate hireDate, String status,
                               String source, Long userId, String username, String role, boolean accountActive,
                               boolean departmentManager, String phone, String commuteDistance, String transportMode,
                               int version) {}

    public record EmployeeInput(String employeeId, String fullName, String departmentId, String jobTitle,
                                String employmentType, String scheduleId, LocalDate hireDate, String phone,
                                String commuteDistance, String transportMode, Integer version) {}

    private static final String SELECT = """
            SELECT e.*, d.name AS department_name, s.name AS schedule_name, s.start_time, s.end_time,
                   u.user_id, u.username, u.role_code, u.active AS account_active,
                   EXISTS (SELECT 1 FROM departments dm WHERE dm.manager_employee_id = e.employee_id) AS is_manager
            FROM employees e
            JOIN departments d ON d.department_id = e.department_id
            JOIN work_schedules s ON s.schedule_id = e.schedule_id
            LEFT JOIN user_accounts u ON u.employee_id = e.employee_id
            """;

    private EmployeeView map(ResultSet rs, boolean sensitive) throws SQLException {
        return new EmployeeView(rs.getString("employee_id"), rs.getString("full_name"), rs.getString("department_id"),
                rs.getString("department_name"), rs.getString("job_title"), rs.getString("employment_type"),
                rs.getString("schedule_id"), rs.getString("schedule_name"), rs.getTime("start_time").toLocalTime(),
                rs.getTime("end_time").toLocalTime(), rs.getDate("hire_date").toLocalDate(), rs.getString("status"),
                rs.getString("source"), (Long) rs.getObject("user_id"), rs.getString("username"), rs.getString("role_code"),
                rs.getBoolean("account_active"), rs.getBoolean("is_manager"),
                sensitive ? crypto.decrypt(rs.getString("phone_enc")) : null,
                sensitive ? crypto.decrypt(rs.getString("commute_distance_enc")) : null,
                sensitive ? crypto.decrypt(rs.getString("transport_mode_enc")) : null,
                rs.getInt("version"));
    }

    /** Personal data (phone, commute, transport) is decrypted only for the HR Manager. */
    private static boolean canSeeSensitive(AppUserDetails u) {
        return u.role() == Role.HR_MANAGER;
    }

    private static String scopeDepartment(AppUserDetails u, String requested) {
        if (u.isCompanyWide()) return requested;
        if (u.departmentScope() != null) {
            if (requested != null && !requested.isBlank() && !requested.equals(u.departmentScope())) {
                throw ApiException.forbidden("OUT_OF_SCOPE", "You can only see your own department");
            }
            return u.departmentScope();
        }
        throw ApiException.forbidden("FORBIDDEN", "You do not have access to the employee list");
    }

    public PageResponse<EmployeeView> search(String q, String departmentId, String status, String scheduleId, int page, int size) {
        AppUserDetails u = CurrentUser.get();
        String dept = scopeDepartment(u, departmentId);
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (dept != null && !dept.isBlank()) { where.append(" AND e.department_id = ?"); args.add(dept); }
        if (status != null && !status.isBlank()) { where.append(" AND e.status = ?"); args.add(status); }
        if (scheduleId != null && !scheduleId.isBlank()) { where.append(" AND e.schedule_id = ?"); args.add(scheduleId); }
        if (q != null && !q.isBlank()) {
            where.append(" AND (e.full_name LIKE ? OR e.employee_id LIKE ? OR e.job_title LIKE ?)");
            for (int i = 0; i < 3; i++) args.add("%" + q.trim() + "%");
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM employees e" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add(page * size);
        boolean sensitive = canSeeSensitive(u);
        List<EmployeeView> items = jdbc.query(SELECT + where + " ORDER BY e.employee_id LIMIT ? OFFSET ?",
                (rs, i) -> map(rs, sensitive), pageArgs.toArray());
        return new PageResponse<>(items, page, size, total == null ? 0 : total);
    }

    public EmployeeView get(String id) {
        AppUserDetails u = CurrentUser.get();
        EmployeeView e = jdbc.query(SELECT + " WHERE e.employee_id = ?", (rs, i) -> map(rs, canSeeSensitive(u)), id)
                .stream().findFirst().orElseThrow(() -> ApiException.notFound("Employee " + id));
        if (!u.isCompanyWide() && !(u.departmentScope() != null && u.departmentScope().equals(e.departmentId()))
                && !id.equals(u.employeeId())) {
            throw ApiException.forbidden("OUT_OF_SCOPE", "You cannot see this employee");
        }
        return e;
    }

    /** Employee page: profile + statistics + recent attendance. */
    public Map<String, Object> details(String id) {
        EmployeeView e = get(id);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("employee", e);
        m.put("stats", jdbc.queryForMap("""
                SELECT COUNT(*) AS records, COALESCE(SUM(arrival_time IS NOT NULL), 0) AS presentDays,
                       COALESCE(SUM(late_minutes > 0), 0) AS lateDays, COALESCE(SUM(status = 'ABSENT'), 0) AS absentDays,
                       COALESCE(SUM(status = 'MISSING_CHECKOUT'), 0) AS missingCheckouts,
                       COALESCE(SUM(early_leave_minutes > 0), 0) AS earlyLeaves,
                       ROUND(AVG(CASE WHEN late_minutes > 0 THEN late_minutes END), 1) AS avgLateMinutes,
                       MIN(work_date) AS firstDay, MAX(work_date) AS lastDay
                FROM attendance_records WHERE employee_id = ?""", id));
        m.put("recent", attendance.search(new AttendanceQueryService.Filter(null, null, null, id, null, null, "workDate", "desc"),
                0, 10).items());
        return m;
    }

    @Transactional
    public EmployeeView create(EmployeeInput in) {
        validate(in);
        String id = in.employeeId() == null || in.employeeId().isBlank() ? nextId() : in.employeeId().trim().toUpperCase();
        jdbc.update("""
                INSERT INTO employees (employee_id, full_name, department_id, job_title, employment_type, schedule_id, hire_date,
                                       status, phone_enc, commute_distance_enc, transport_mode_enc, source)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?, 'APP')""",
                id, in.fullName().trim(), in.departmentId(), in.jobTitle().trim(), in.employmentType(), in.scheduleId(),
                in.hireDate(), crypto.encrypt(in.phone()), crypto.encrypt(in.commuteDistance()), crypto.encrypt(in.transportMode()));
        audit.log("EMPLOYEE_CREATED", "EMPLOYEE", id, in.fullName().trim() + ", " + in.departmentId() + ", " + in.scheduleId());
        return get(id);
    }

    @Transactional
    public EmployeeView update(String id, EmployeeInput in) {
        EmployeeView old = get(id);
        validate(in);
        int n = jdbc.update("""
                UPDATE employees SET full_name = ?, department_id = ?, job_title = ?, employment_type = ?, schedule_id = ?,
                       hire_date = ?, phone_enc = ?, commute_distance_enc = ?, transport_mode_enc = ?, version = version + 1
                WHERE employee_id = ? AND version = ?""",
                in.fullName().trim(), in.departmentId(), in.jobTitle().trim(), in.employmentType(), in.scheduleId(), in.hireDate(),
                crypto.encrypt(in.phone()), crypto.encrypt(in.commuteDistance()), crypto.encrypt(in.transportMode()),
                id, in.version() == null ? old.version() : in.version());
        if (n == 0) throw ApiException.conflict("STALE_EMPLOYEE", "The employee was changed by someone else. Reload and try again");
        List<String> changes = new ArrayList<>();
        if (!old.departmentId().equals(in.departmentId())) changes.add("department " + old.departmentId() + " -> " + in.departmentId());
        if (!old.scheduleId().equals(in.scheduleId())) changes.add("schedule " + old.scheduleId() + " -> " + in.scheduleId());
        if (!old.fullName().equals(in.fullName().trim())) changes.add("name");
        if (!old.jobTitle().equals(in.jobTitle().trim())) changes.add("job title");
        audit.log("EMPLOYEE_UPDATED", "EMPLOYEE", id, changes.isEmpty() ? "details updated" : String.join(", ", changes));
        return get(id);
    }

    /** Deactivation also deactivates the employee's user account (no more sign-in, no check-in). */
    @Transactional
    public EmployeeView setActive(String id, boolean active) {
        EmployeeView e = get(id);
        if (active == "ACTIVE".equals(e.status())) return e;
        AppUserDetails me = CurrentUser.get();
        if (id.equals(me.employeeId())) throw ApiException.badRequest("SELF_DEACTIVATION", "You cannot deactivate yourself");
        jdbc.update("UPDATE employees SET status = ?, version = version + 1 WHERE employee_id = ?", active ? "ACTIVE" : "INACTIVE", id);
        if (!active) {
            int n = jdbc.update("UPDATE user_accounts SET active = FALSE WHERE employee_id = ? AND active = TRUE", id);
            if (n > 0) audit.log("USER_DEACTIVATED", "USER", e.userId(), "because employee " + id + " was deactivated");
        }
        audit.log(active ? "EMPLOYEE_ACTIVATED" : "EMPLOYEE_DEACTIVATED", "EMPLOYEE", id, e.fullName());
        return get(id);
    }

    public List<String> jobTitles() {
        return jdbc.queryForList("SELECT DISTINCT job_title FROM employees ORDER BY job_title", String.class);
    }

    private void validate(EmployeeInput in) {
        if (in.fullName() == null || in.fullName().trim().length() < 2) throw ApiException.badRequest("NAME_REQUIRED", "Enter the full name");
        if (in.jobTitle() == null || in.jobTitle().isBlank()) throw ApiException.badRequest("JOB_REQUIRED", "Enter the job title");
        if (in.employmentType() == null || !EMPLOYMENT_TYPES.contains(in.employmentType())) {
            throw ApiException.badRequest("BAD_EMPLOYMENT_TYPE", "Employment type must be one of " + EMPLOYMENT_TYPES);
        }
        if (in.hireDate() == null) throw ApiException.badRequest("HIRE_DATE_REQUIRED", "Enter the hire date");
        Integer d = jdbc.queryForObject("SELECT COUNT(*) FROM departments WHERE department_id = ?", Integer.class, in.departmentId());
        if (d == null || d == 0) throw ApiException.badRequest("UNKNOWN_DEPARTMENT", "Choose an existing department");
        Integer s = jdbc.queryForObject("SELECT COUNT(*) FROM work_schedules WHERE schedule_id = ? AND active = TRUE",
                Integer.class, in.scheduleId());
        if (s == null || s == 0) throw ApiException.badRequest("UNKNOWN_SCHEDULE", "Choose an active work schedule");
        if (in.employeeId() != null && !in.employeeId().isBlank() && !in.employeeId().trim().toUpperCase().matches(EMPLOYEE_ID_FORMAT)) {
            throw ApiException.badRequest("BAD_EMPLOYEE_ID", "Employee ID must be 'E' followed by 4 digits, e.g. E0241");
        }
    }

    /** Company encoding of employee identifiers: prefix E + 4-digit sequence (docs/09 §9.8). */
    public static final String EMPLOYEE_ID_FORMAT = "^E[0-9]{4}$";

    private String nextId() {
        Integer max = jdbc.queryForObject("""
                SELECT COALESCE(MAX(CAST(SUBSTRING(employee_id, 2) AS UNSIGNED)), 0) FROM employees WHERE employee_id REGEXP '^E[0-9]+$'""",
                Integer.class);
        int next = (max == null ? 0 : max) + 1;
        if (next > 9999) throw ApiException.conflict("ID_SPACE_FULL", "All IDs E0001-E9999 are used; extend the encoding to 5 digits");
        return String.format("E%04d", next);
    }
}
