package dz.pointage.organization;

import dz.pointage.common.ApiException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

/** Read helper: an employee with department and work schedule, as needed by the attendance rules. */
@Component
public class EmployeeDirectory {
    public record EmployeeInfo(String employeeId, String fullName, String departmentId, String departmentName,
                               String jobTitle, String status, LocalDate hireDate, String scheduleId,
                               String scheduleName, LocalTime start, LocalTime end, int graceMinutes) {
        public boolean active() { return "ACTIVE".equals(status); }
    }

    static final String SELECT = """
            SELECT e.employee_id, e.full_name, e.department_id, d.name AS department_name, e.job_title, e.status,
                   e.hire_date, s.schedule_id, s.name AS schedule_name, s.start_time, s.end_time, s.grace_minutes
            FROM employees e
            JOIN departments d ON d.department_id = e.department_id
            JOIN work_schedules s ON s.schedule_id = e.schedule_id
            """;

    static final RowMapper<EmployeeInfo> MAPPER = (rs, i) -> new EmployeeInfo(rs.getString("employee_id"),
            rs.getString("full_name"), rs.getString("department_id"), rs.getString("department_name"),
            rs.getString("job_title"), rs.getString("status"), rs.getDate("hire_date").toLocalDate(),
            rs.getString("schedule_id"), rs.getString("schedule_name"), rs.getTime("start_time").toLocalTime(),
            rs.getTime("end_time").toLocalTime(), rs.getInt("grace_minutes"));

    private final JdbcTemplate jdbc;

    public EmployeeDirectory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<EmployeeInfo> find(String employeeId) {
        return jdbc.query(SELECT + " WHERE e.employee_id = ?", MAPPER, employeeId).stream().findFirst();
    }

    public EmployeeInfo get(String employeeId) {
        return find(employeeId).orElseThrow(() -> ApiException.notFound("Employee " + employeeId));
    }

    /** Finds by ID ("E0001") or label ("Employee_001"), used by the TCP lookup. */
    public Optional<EmployeeInfo> findByIdOrName(String key) {
        String k = key == null ? "" : key.trim();
        return jdbc.query(SELECT + " WHERE e.employee_id = ? OR e.full_name = ? LIMIT 1", MAPPER, k.toUpperCase(), k)
                .stream().findFirst();
    }

    public List<EmployeeInfo> activeEmployees() {
        return jdbc.query(SELECT + " WHERE e.status = 'ACTIVE' ORDER BY e.employee_id", MAPPER);
    }
}
