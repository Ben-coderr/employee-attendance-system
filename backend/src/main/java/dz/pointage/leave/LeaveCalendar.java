package dz.pointage.leave;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Read-only view of APPROVED leave, used by the day close (no absence on a leave day) and the dashboards.
 * Kept separate from LeaveService so attendance code does not depend on the request workflow.
 */
@Component
public class LeaveCalendar {
    private final JdbcTemplate jdbc;

    public LeaveCalendar(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Leave type of the employee's approved leave covering this day, or null. */
    public String approvedLeave(String employeeId, LocalDate day) {
        return jdbc.query("""
                SELECT leave_type FROM leave_requests
                WHERE employee_id = ? AND status = 'APPROVED' AND ? BETWEEN start_date AND end_date LIMIT 1""",
                rs -> rs.next() ? rs.getString(1) : null, employeeId, day);
    }

    /** employee id → leave type, for every employee on approved leave that day. */
    public Map<String, String> onLeave(LocalDate day) {
        Map<String, String> m = new HashMap<>();
        jdbc.query("""
                SELECT employee_id, leave_type FROM leave_requests
                WHERE status = 'APPROVED' AND ? BETWEEN start_date AND end_date""",
                rs -> { m.put(rs.getString(1), rs.getString(2)); }, day);
        return m;
    }
}
