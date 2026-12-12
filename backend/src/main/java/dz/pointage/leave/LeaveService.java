package dz.pointage.leave;

import dz.pointage.audit.AuditService;
import dz.pointage.common.ApiException;
import dz.pointage.common.PageResponse;
import dz.pointage.observer.AttendanceEvent;
import dz.pointage.observer.AttendanceEventPublisher;
import dz.pointage.observer.AttendanceEventType;
import dz.pointage.organization.EmployeeDirectory;
import dz.pointage.organization.EmployeeDirectory.EmployeeInfo;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.CurrentUser;
import dz.pointage.settings.SettingsService;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leave requests: the employee asks in advance, HR approves or rejects.
 * <ul>
 *   <li>Planned absences only: the first day is today or later. A past absence is handled by a correction request.</li>
 *   <li>No two pending/approved leaves of the same employee may overlap.</li>
 *   <li>An approved leave day is not recorded as an absence by the day close.</li>
 *   <li>Same controls as corrections: no self-approval, optimistic locking, every decision audited.</li>
 * </ul>
 * Leave balances (days left per year) are a payroll/HR policy matter and are out of scope.
 */
@Service
public class LeaveService {
    public static final Set<String> TYPES = Set.of("ANNUAL", "SICK", "TRAINING", "UNPAID", "OTHER");
    static final int MAX_CALENDAR_DAYS = 60;
    static final int MAX_DAYS_AHEAD = 365;

    private final JdbcTemplate jdbc;
    private final EmployeeDirectory directory;
    private final SettingsService settings;
    private final AttendanceEventPublisher events;
    private final AuditService audit;
    private final Clock clock;

    public LeaveService(JdbcTemplate jdbc, EmployeeDirectory directory, SettingsService settings,
                        AttendanceEventPublisher events, AuditService audit, Clock clock) {
        this.jdbc = jdbc;
        this.directory = directory;
        this.settings = settings;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    public record LeaveView(long leaveId, String employeeId, String employeeName, String departmentId,
                            String departmentName, String leaveType, LocalDate startDate, LocalDate endDate,
                            int workingDays, String reason, String status, String submittedBy, LocalDateTime submittedAt,
                            String reviewedBy, String reviewComment, LocalDateTime reviewedAt, int version) {}

    private static final String SELECT = """
            SELECT l.*, e.full_name, e.department_id, d.name AS department_name, su.username AS submitted_name,
                   ru.username AS reviewed_name
            FROM leave_requests l
            JOIN employees e ON e.employee_id = l.employee_id
            JOIN departments d ON d.department_id = e.department_id
            JOIN user_accounts su ON su.user_id = l.submitted_by
            LEFT JOIN user_accounts ru ON ru.user_id = l.reviewed_by
            """;

    private RowMapper<LeaveView> mapper() {
        return (rs, i) -> {
            LocalDate start = rs.getDate("start_date").toLocalDate();
            LocalDate end = rs.getDate("end_date").toLocalDate();
            return new LeaveView(rs.getLong("leave_id"), rs.getString("employee_id"), rs.getString("full_name"),
                    rs.getString("department_id"), rs.getString("department_name"), rs.getString("leave_type"), start, end,
                    workingDays(start, end), rs.getString("reason"), rs.getString("status"), rs.getString("submitted_name"),
                    ts(rs.getTimestamp("submitted_at")), rs.getString("reviewed_name"), rs.getString("review_comment"),
                    ts(rs.getTimestamp("reviewed_at")), rs.getInt("version"));
        };
    }

    /** Working days (per the company's working-day setting) between two dates, both included. */
    public int workingDays(LocalDate start, LocalDate end) {
        int n = 0;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            if (settings.isWorkingDay(d)) n++;
        }
        return n;
    }

    // ------------------------------------------------------------------ employee side

    @Transactional
    public LeaveView submit(String type, LocalDate start, LocalDate end, String reason) {
        AppUserDetails user = CurrentUser.get();
        String employeeId = CurrentUser.employeeId();
        LocalDate today = LocalDate.now(clock);
        String t = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(t)) {
            throw ApiException.badRequest("BAD_LEAVE_TYPE", "Leave type must be one of " + String.join(", ", List.of(
                    "ANNUAL", "SICK", "TRAINING", "UNPAID", "OTHER")));
        }
        if (start == null || end == null) throw ApiException.badRequest("INVALID_DATE", "Give the first and the last day");
        if (start.isBefore(today)) {
            throw ApiException.badRequest("LEAVE_IN_PAST",
                    "Leave is requested in advance. For a past day, submit a correction request instead");
        }
        if (end.isBefore(start)) throw ApiException.badRequest("INVALID_PERIOD", "The last day is before the first day");
        if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_CALENDAR_DAYS) {
            throw ApiException.badRequest("PERIOD_TOO_LONG", "A request covers at most " + MAX_CALENDAR_DAYS + " days");
        }
        if (start.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw ApiException.badRequest("TOO_FAR_AHEAD", "Leave can be requested at most one year ahead");
        }
        if (workingDays(start, end) == 0) {
            throw ApiException.badRequest("NO_WORKING_DAY", "The period contains no working day");
        }
        if (("UNPAID".equals(t) || "OTHER".equals(t)) && (reason == null || reason.trim().length() < 5)) {
            throw ApiException.badRequest("REASON_REQUIRED", "Give a short reason for this type of leave");
        }
        Integer overlap = jdbc.queryForObject("""
                SELECT COUNT(*) FROM leave_requests WHERE employee_id = ? AND status IN ('PENDING','APPROVED')
                AND start_date <= ? AND end_date >= ?""", Integer.class, employeeId, end, start);
        if (overlap != null && overlap > 0) {
            throw ApiException.conflict("LEAVE_OVERLAP", "You already have a pending or approved leave in this period");
        }
        String r = reason == null || reason.isBlank() ? null : reason.trim();
        GeneratedKeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO leave_requests (employee_id, leave_type, start_date, end_date, reason, submitted_by, submitted_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)""", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, employeeId);
            ps.setString(2, t);
            ps.setObject(3, start);
            ps.setObject(4, end);
            ps.setString(5, r);
            ps.setLong(6, user.userId());
            ps.setTimestamp(7, Timestamp.valueOf(LocalDateTime.now(clock)));
            return ps;
        }, kh);
        long id = kh.getKey().longValue();
        audit.log("LEAVE_REQUESTED", "LEAVE_REQUEST", id, employeeId + " " + t + " " + start + " → " + end);
        EmployeeInfo emp = directory.get(employeeId);
        events.publish(AttendanceEvent.of(AttendanceEventType.LEAVE_SUBMITTED, LocalDateTime.now(clock))
                .employee(emp.employeeId(), emp.fullName(), emp.departmentId(), emp.departmentName())
                .request(id).targetUser(user.userId())
                .message(label(t) + " leave " + period(start, end)).build());
        return get(id);
    }

    /** The employee withdraws a pending request, or an approved leave that has not started yet. */
    @Transactional
    public LeaveView cancel(long leaveId) {
        LeaveView l = get(leaveId);
        if (!l.employeeId().equals(CurrentUser.get().employeeId())) {
            throw ApiException.forbidden("NOT_YOUR_REQUEST", "You can only cancel your own leave");
        }
        LocalDate today = LocalDate.now(clock);
        int n = jdbc.update("""
                UPDATE leave_requests SET status = 'CANCELLED', version = version + 1
                WHERE leave_id = ? AND (status = 'PENDING' OR (status = 'APPROVED' AND start_date > ?))""", leaveId, today);
        if (n == 0) {
            throw ApiException.conflict("CANNOT_CANCEL", "Only a pending request or a leave that has not started can be cancelled");
        }
        audit.log("LEAVE_CANCELLED", "LEAVE_REQUEST", leaveId, l.employeeId() + " " + period(l.startDate(), l.endDate()));
        return get(leaveId);
    }

    // ------------------------------------------------------------------ HR side

    @Transactional
    public LeaveView decide(long leaveId, boolean approve, String comment, int version) {
        AppUserDetails hr = CurrentUser.get();
        LeaveView l = get(leaveId);
        if (l.employeeId().equals(hr.employeeId())) {
            throw ApiException.forbidden("SELF_APPROVAL_FORBIDDEN", "You cannot process your own leave");
        }
        if (!approve && (comment == null || comment.trim().length() < 5)) {
            throw ApiException.badRequest("COMMENT_REQUIRED", "Give the reason for the rejection");
        }
        if (approve && l.endDate().isBefore(LocalDate.now(clock))) {
            throw ApiException.badRequest("LEAVE_IN_PAST", "This leave is over; it can only be rejected");
        }
        String c = comment == null || comment.isBlank() ? null : comment.trim();
        int n = jdbc.update("""
                UPDATE leave_requests SET status = ?, reviewed_by = ?, review_comment = ?, reviewed_at = ?, version = version + 1
                WHERE leave_id = ? AND version = ? AND status = 'PENDING'""",
                approve ? "APPROVED" : "REJECTED", hr.userId(), c, Timestamp.valueOf(LocalDateTime.now(clock)), leaveId, version);
        if (n == 0) {
            throw ApiException.conflict("ALREADY_PROCESSED",
                    "This request was already processed or changed by someone else. Reload it to see the current state");
        }
        audit.log(approve ? "LEAVE_APPROVED" : "LEAVE_REJECTED", "LEAVE_REQUEST", leaveId,
                l.employeeId() + " " + l.leaveType() + " " + period(l.startDate(), l.endDate()) + (c == null ? "" : ", comment: " + c));
        EmployeeInfo emp = directory.get(l.employeeId());
        events.publish(AttendanceEvent.of(approve ? AttendanceEventType.LEAVE_APPROVED : AttendanceEventType.LEAVE_REJECTED,
                        LocalDateTime.now(clock))
                .employee(emp.employeeId(), emp.fullName(), emp.departmentId(), emp.departmentName()).request(leaveId)
                .message(label(l.leaveType()) + " leave " + period(l.startDate(), l.endDate()) + " "
                        + (approve ? "approved" : "rejected") + " by " + hr.username() + (c == null ? "." : ": " + c))
                .build());
        return get(leaveId);
    }

    // ------------------------------------------------------------------ queries

    public LeaveView get(long id) {
        return jdbc.query(SELECT + " WHERE l.leave_id = ?", mapper(), id).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Leave request"));
    }

    public LeaveView getScoped(long id) {
        LeaveView l = get(id);
        AppUserDetails u = CurrentUser.get();
        if (u.isCompanyWide() || l.employeeId().equals(u.employeeId())
                || (u.departmentScope() != null && u.departmentScope().equals(l.departmentId()))) {
            return l;
        }
        throw ApiException.forbidden("OUT_OF_SCOPE", "You cannot see this leave request");
    }

    /** @param on only leave covering this day (for "who is away today") */
    public PageResponse<LeaveView> search(String status, String employeeId, String departmentId, String q, LocalDate on,
                                          int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) { where.append(" AND l.status = ?"); args.add(status); }
        if (employeeId != null && !employeeId.isBlank()) { where.append(" AND l.employee_id = ?"); args.add(employeeId); }
        if (departmentId != null && !departmentId.isBlank()) { where.append(" AND e.department_id = ?"); args.add(departmentId); }
        if (on != null) { where.append(" AND ? BETWEEN l.start_date AND l.end_date"); args.add(on); }
        if (q != null && !q.isBlank()) {
            where.append(" AND (e.full_name LIKE ? OR l.employee_id LIKE ? OR l.reason LIKE ?)");
            for (int i = 0; i < 3; i++) args.add("%" + q.trim() + "%");
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM leave_requests l JOIN employees e ON e.employee_id = l.employee_id"
                + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add(page * size);
        List<LeaveView> items = jdbc.query(SELECT + where
                + " ORDER BY (l.status = 'PENDING') DESC, l.start_date DESC, l.leave_id DESC LIMIT ? OFFSET ?", mapper(),
                pageArgs.toArray());
        return new PageResponse<>(items, page, size, total == null ? 0 : total);
    }

    public Map<String, Long> counts(String departmentId) {
        Map<String, Long> m = new LinkedHashMap<>();
        if (departmentId == null) {
            jdbc.query("SELECT status, COUNT(*) FROM leave_requests GROUP BY status", rs -> { m.put(rs.getString(1), rs.getLong(2)); });
        } else {
            jdbc.query("""
                    SELECT l.status, COUNT(*) FROM leave_requests l JOIN employees e ON e.employee_id = l.employee_id
                    WHERE e.department_id = ? GROUP BY l.status""", rs -> { m.put(rs.getString(1), rs.getLong(2)); }, departmentId);
        }
        return m;
    }

    private static String label(String type) {
        return type.charAt(0) + type.substring(1).toLowerCase(Locale.ROOT);
    }

    private static String period(LocalDate s, LocalDate e) {
        return s.equals(e) ? "on " + s : "from " + s + " to " + e;
    }

    private static LocalDateTime ts(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }
}
