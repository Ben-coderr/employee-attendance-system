package dz.pointage.attendance;

import dz.pointage.common.ApiException;
import dz.pointage.common.PageResponse;
import dz.pointage.security.AppUserDetails;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Attendance search with data scoping enforced on the server:
 * HR and management see all departments, a department manager only their department,
 * every other user only their own records.
 */
@Service
public class AttendanceQueryService {
    private static final Map<String, String> SORTS = Map.of(
            "workDate", "r.work_date", "employee", "e.full_name", "department", "d.name",
            "arrival", "r.arrival_time", "late", "r.late_minutes", "status", "r.status");

    private final JdbcTemplate jdbc;

    public AttendanceQueryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Filter(LocalDate from, LocalDate to, String departmentId, String employeeId, String status, String q,
                         String sort, String direction) {}

    /** Applies the caller's scope to the filter, or refuses access to data outside it. */
    public Filter scoped(AppUserDetails user, Filter f) {
        if (user.isCompanyWide()) return f;
        if (user.departmentScope() != null) {
            if (f.departmentId() != null && !f.departmentId().isBlank() && !f.departmentId().equals(user.departmentScope())) {
                throw ApiException.forbidden("OUT_OF_SCOPE", "You can only see your own department");
            }
            if (f.employeeId() != null && !f.employeeId().isBlank()) {
                Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM employees WHERE employee_id = ? AND department_id = ?",
                        Integer.class, f.employeeId(), user.departmentScope());
                if (n == null || n == 0) throw ApiException.forbidden("OUT_OF_SCOPE", "This employee is not in your department");
            }
            return new Filter(f.from(), f.to(), user.departmentScope(), f.employeeId(), f.status(), f.q(), f.sort(), f.direction());
        }
        if (f.employeeId() != null && !f.employeeId().isBlank() && !f.employeeId().equals(user.employeeId())) {
            throw ApiException.forbidden("OUT_OF_SCOPE", "You can only see your own attendance");
        }
        if (user.employeeId() == null) throw ApiException.forbidden("OUT_OF_SCOPE", "No attendance data for this account");
        return new Filter(f.from(), f.to(), null, user.employeeId(), f.status(), f.q(), f.sort(), f.direction());
    }

    public PageResponse<AttendanceRecordView> search(Filter f, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (f.from() != null) { where.append(" AND r.work_date >= ?"); args.add(f.from()); }
        if (f.to() != null) { where.append(" AND r.work_date <= ?"); args.add(f.to()); }
        if (notBlank(f.departmentId())) { where.append(" AND e.department_id = ?"); args.add(f.departmentId()); }
        if (notBlank(f.employeeId())) { where.append(" AND r.employee_id = ?"); args.add(f.employeeId()); }
        if (notBlank(f.status())) {
            switch (f.status()) {
                case "LATE" -> where.append(" AND r.late_minutes > 0");
                case "ON_TIME" -> where.append(" AND r.arrival_time IS NOT NULL AND r.late_minutes = 0");
                case "EARLY_LEAVE" -> where.append(" AND r.early_leave_minutes > 0");
                case "CORRECTED" -> where.append(" AND r.is_corrected = TRUE");
                case "PRESENT", "ABSENT", "MISSING_CHECKOUT", "IN_PROGRESS" -> {
                    where.append(" AND r.status = ?");
                    args.add(f.status());
                }
                default -> throw ApiException.badRequest("BAD_STATUS", "Unknown status filter " + f.status());
            }
        }
        if (notBlank(f.q())) {
            where.append(" AND (e.full_name LIKE ? OR r.employee_id LIKE ?)");
            args.add("%" + f.q().trim() + "%");
            args.add("%" + f.q().trim() + "%");
        }
        String base = """
                FROM attendance_records r
                JOIN employees e ON e.employee_id = r.employee_id
                JOIN departments d ON d.department_id = e.department_id""";
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + base + where, Long.class, args.toArray());
        String col = SORTS.getOrDefault(f.sort() == null ? "workDate" : f.sort(), "r.work_date");
        String dir = "asc".equalsIgnoreCase(f.direction()) ? "ASC" : "DESC";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add(page * size);
        List<AttendanceRecordView> items = jdbc.query(AttendanceRecordView.SELECT + where + " ORDER BY " + col + " " + dir
                + ", r.employee_id ASC LIMIT ? OFFSET ?", AttendanceRecordView.MAPPER, pageArgs.toArray());
        return new PageResponse<>(items, page, size, total == null ? 0 : total);
    }

    public AttendanceRecordView get(long id) {
        return jdbc.query(AttendanceRecordView.SELECT + " WHERE r.record_id = ?", AttendanceRecordView.MAPPER, id)
                .stream().findFirst().orElseThrow(() -> ApiException.notFound("Attendance record"));
    }

    /** Throws 403 when the record is outside the caller's scope. */
    public AttendanceRecordView getScoped(AppUserDetails user, long id) {
        AttendanceRecordView r = get(id);
        if (user.isCompanyWide()) return r;
        if (user.departmentScope() != null && user.departmentScope().equals(r.departmentId())) return r;
        if (r.employeeId().equals(user.employeeId())) return r;
        throw ApiException.forbidden("OUT_OF_SCOPE", "You cannot see this record");
    }

    public record CorrectionEntry(long correctionId, Long requestId, LocalDateTime oldArrival, LocalDateTime oldDeparture,
                                  String oldStatus, Integer oldLateMinutes, LocalDateTime newArrival,
                                  LocalDateTime newDeparture, String newStatus, Integer newLateMinutes, String reason,
                                  String correctedBy, LocalDateTime correctedAt) {}

    public List<CorrectionEntry> corrections(long recordId) {
        return jdbc.query("""
                SELECT c.*, u.username FROM attendance_corrections c JOIN user_accounts u ON u.user_id = c.corrected_by
                WHERE c.record_id = ? ORDER BY c.correction_id""", (rs, i) -> new CorrectionEntry(
                rs.getLong("correction_id"), (Long) rs.getObject("request_id"), ts(rs.getTimestamp("old_arrival")),
                ts(rs.getTimestamp("old_departure")), rs.getString("old_status"), (Integer) rs.getObject("old_late_minutes"),
                ts(rs.getTimestamp("new_arrival")), ts(rs.getTimestamp("new_departure")), rs.getString("new_status"),
                (Integer) rs.getObject("new_late_minutes"), rs.getString("reason"), rs.getString("username"),
                ts(rs.getTimestamp("corrected_at"))), recordId);
    }

    private static LocalDateTime ts(java.sql.Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
