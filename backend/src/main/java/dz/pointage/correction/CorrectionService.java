package dz.pointage.correction;

import dz.pointage.attendance.AttendanceCalculator;
import dz.pointage.attendance.AttendanceCalculator.Shift;
import dz.pointage.attendance.AttendanceQueryService;
import dz.pointage.attendance.AttendanceRecordView;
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
import java.sql.Types;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Correction requests (employee → HR) and authorized corrections (HR).
 * <ul>
 *   <li>The original values are preserved: every change writes a row in attendance_corrections
 *       (append-only) with old and new values, the reason and the user responsible (R8).</li>
 *   <li>Two HR users cannot process the same request twice: optimistic locking on the version column.</li>
 *   <li>An HR user cannot correct or approve their own attendance (segregation of duties).</li>
 * </ul>
 */
@Service
public class CorrectionService {
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final JdbcTemplate jdbc;
    private final AttendanceQueryService query;
    private final EmployeeDirectory directory;
    private final SettingsService settings;
    private final AttendanceEventPublisher events;
    private final AuditService audit;
    private final Clock clock;

    public CorrectionService(JdbcTemplate jdbc, AttendanceQueryService query, EmployeeDirectory directory,
                             SettingsService settings, AttendanceEventPublisher events, AuditService audit, Clock clock) {
        this.jdbc = jdbc;
        this.query = query;
        this.directory = directory;
        this.settings = settings;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    public record CorrectionRequestView(long requestId, String employeeId, String employeeName, String departmentId,
                                        String departmentName, Long recordId, LocalDate workDate,
                                        LocalDateTime currentArrival, LocalDateTime currentDeparture, String currentStatus,
                                        LocalDateTime requestedArrival, LocalDateTime requestedDeparture, String reason,
                                        String status, String submittedBy, LocalDateTime submittedAt, String reviewedBy,
                                        String reviewComment, LocalDateTime reviewedAt, int version) {}

    private static final String SELECT = """
            SELECT q.*, e.full_name, e.department_id, d.name AS department_name, su.username AS submitted_name,
                   ru.username AS reviewed_name, r.arrival_time AS cur_arrival, r.departure_time AS cur_departure,
                   r.status AS cur_status
            FROM correction_requests q
            JOIN employees e ON e.employee_id = q.employee_id
            JOIN departments d ON d.department_id = e.department_id
            JOIN user_accounts su ON su.user_id = q.submitted_by
            LEFT JOIN user_accounts ru ON ru.user_id = q.reviewed_by
            LEFT JOIN attendance_records r ON r.record_id = q.record_id
            """;

    private static final RowMapper<CorrectionRequestView> MAPPER = (rs, i) -> new CorrectionRequestView(
            rs.getLong("request_id"), rs.getString("employee_id"), rs.getString("full_name"), rs.getString("department_id"),
            rs.getString("department_name"), (Long) rs.getObject("record_id"), rs.getDate("work_date").toLocalDate(),
            ts(rs.getTimestamp("cur_arrival")), ts(rs.getTimestamp("cur_departure")), rs.getString("cur_status"),
            ts(rs.getTimestamp("requested_arrival")), ts(rs.getTimestamp("requested_departure")), rs.getString("reason"),
            rs.getString("status"), rs.getString("submitted_name"), ts(rs.getTimestamp("submitted_at")),
            rs.getString("reviewed_name"), rs.getString("review_comment"), ts(rs.getTimestamp("reviewed_at")),
            rs.getInt("version"));

    // ------------------------------------------------------------------ employee side

    @Transactional
    public CorrectionRequestView submit(LocalDate workDate, LocalDateTime arrival, LocalDateTime departure, String reason) {
        AppUserDetails user = CurrentUser.get();
        String employeeId = CurrentUser.employeeId();
        LocalDate today = LocalDate.now(clock);
        if (workDate == null || workDate.isAfter(today)) {
            throw ApiException.badRequest("INVALID_DATE", "Choose a past or current working day");
        }
        if (workDate.isBefore(today.minusDays(60))) {
            throw ApiException.badRequest("TOO_OLD", "Requests are accepted for the last 60 days only");
        }
        if (reason == null || reason.trim().length() < 10) {
            throw ApiException.badRequest("REASON_REQUIRED", "Explain the problem in at least 10 characters");
        }
        if (arrival != null && departure != null && departure.isBefore(arrival)) {
            throw ApiException.badRequest("INVALID_DEPARTURE", "Departure cannot be earlier than arrival");
        }
        validatePlausible(workDate, arrival, departure);
        Integer pending = jdbc.queryForObject("""
                SELECT COUNT(*) FROM correction_requests WHERE employee_id = ? AND work_date = ? AND status = 'PENDING'""",
                Integer.class, employeeId, workDate);
        if (pending != null && pending > 0) {
            throw ApiException.conflict("REQUEST_ALREADY_PENDING", "You already have a pending request for " + workDate);
        }
        Long recordId = jdbc.query("SELECT record_id FROM attendance_records WHERE employee_id = ? AND work_date = ? LIMIT 1",
                rs -> rs.next() ? rs.getLong(1) : null, employeeId, workDate);
        GeneratedKeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO correction_requests (employee_id, record_id, work_date, requested_arrival, requested_departure,
                                                     reason, submitted_by, submitted_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)""", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, employeeId);
            if (recordId == null) ps.setNull(2, Types.BIGINT); else ps.setLong(2, recordId);
            ps.setObject(3, workDate);
            ps.setTimestamp(4, arrival == null ? null : Timestamp.valueOf(arrival));
            ps.setTimestamp(5, departure == null ? null : Timestamp.valueOf(departure));
            ps.setString(6, reason.trim());
            ps.setLong(7, user.userId());
            ps.setTimestamp(8, Timestamp.valueOf(LocalDateTime.now(clock)));
            return ps;
        }, kh);
        long id = kh.getKey().longValue();
        audit.log("CORRECTION_REQUESTED", "CORRECTION_REQUEST", id, employeeId + " for " + workDate);
        EmployeeInfo emp = directory.get(employeeId);
        events.publish(AttendanceEvent.of(AttendanceEventType.CORRECTION_SUBMITTED, LocalDateTime.now(clock))
                .employee(emp.employeeId(), emp.fullName(), emp.departmentId(), emp.departmentName())
                .record(recordId).request(id).targetUser(user.userId())
                .message("Request for " + workDate + ": " + abbreviate(reason.trim(), 120)).build());
        return get(id);
    }

    @Transactional
    public CorrectionRequestView cancel(long requestId) {
        CorrectionRequestView r = get(requestId);
        if (!r.employeeId().equals(CurrentUser.get().employeeId())) {
            throw ApiException.forbidden("NOT_YOUR_REQUEST", "You can only cancel your own requests");
        }
        int n = jdbc.update("UPDATE correction_requests SET status = 'CANCELLED', version = version + 1 WHERE request_id = ? AND status = 'PENDING'",
                requestId);
        if (n == 0) throw ApiException.conflict("ALREADY_PROCESSED", "This request has already been processed");
        audit.log("CORRECTION_CANCELLED", "CORRECTION_REQUEST", requestId, null);
        return get(requestId);
    }

    // ------------------------------------------------------------------ HR side

    @Transactional
    public CorrectionRequestView decide(long requestId, boolean approve, String comment, LocalDateTime arrival,
                                        LocalDateTime departure, Boolean markAbsent, int version) {
        AppUserDetails hr = CurrentUser.get();
        CorrectionRequestView r = get(requestId);
        if (r.employeeId().equals(hr.employeeId())) {
            throw ApiException.forbidden("SELF_APPROVAL_FORBIDDEN", "You cannot process your own request");
        }
        if (!approve && (comment == null || comment.trim().length() < 5)) {
            throw ApiException.badRequest("COMMENT_REQUIRED", "Give the reason for the rejection");
        }
        int n = jdbc.update("""
                UPDATE correction_requests SET status = ?, reviewed_by = ?, review_comment = ?, reviewed_at = ?, version = version + 1
                WHERE request_id = ? AND version = ? AND status = 'PENDING'""",
                approve ? "APPROVED" : "REJECTED", hr.userId(), comment == null || comment.isBlank() ? null : comment.trim(),
                Timestamp.valueOf(LocalDateTime.now(clock)), requestId, version);
        if (n == 0) {
            throw ApiException.conflict("ALREADY_PROCESSED",
                    "This request was already processed or changed by someone else. Reload it to see the current state");
        }
        EmployeeInfo emp = directory.get(r.employeeId());
        if (approve) {
            LocalDateTime a = Boolean.TRUE.equals(markAbsent) ? null : arrival != null ? arrival : r.requestedArrival();
            LocalDateTime d = Boolean.TRUE.equals(markAbsent) ? null : departure != null ? departure : r.requestedDeparture();
            String reason = "Request #" + requestId + ": " + r.reason()
                    + (comment == null || comment.isBlank() ? "" : " | HR: " + comment.trim());
            if (r.recordId() != null) {
                AttendanceRecordView rec = query.get(r.recordId());
                // keep the recorded value for a field the employee did not ask to change
                if (!Boolean.TRUE.equals(markAbsent)) {
                    if (a == null) a = rec.arrivalTime();
                    if (d == null) d = rec.departureTime();
                }
                applyCorrection(rec, a, d, reason, requestId, rec.version());
            } else {
                createCorrectedRecord(emp, r.workDate(), a, d, reason, requestId);
            }
        }
        audit.log(approve ? "CORRECTION_APPROVED" : "CORRECTION_REJECTED", "CORRECTION_REQUEST", requestId,
                r.employeeId() + " " + r.workDate() + (comment == null ? "" : ", comment: " + comment));
        events.publish(AttendanceEvent.of(approve ? AttendanceEventType.CORRECTION_APPROVED : AttendanceEventType.CORRECTION_REJECTED,
                        LocalDateTime.now(clock))
                .employee(emp.employeeId(), emp.fullName(), emp.departmentId(), emp.departmentName())
                .record(r.recordId()).request(requestId)
                .message("Your request for " + r.workDate() + " was " + (approve ? "approved" : "rejected") + " by "
                        + hr.username() + (comment == null || comment.isBlank() ? "." : ": " + comment.trim()))
                .build());
        return get(requestId);
    }

    /** Direct correction by HR (e.g. after a phone call), with a mandatory reason. */
    @Transactional
    public AttendanceRecordView correct(long recordId, LocalDateTime arrival, LocalDateTime departure, String reason, int version) {
        AppUserDetails hr = CurrentUser.get();
        AttendanceRecordView rec = query.get(recordId);
        if (rec.employeeId().equals(hr.employeeId())) {
            throw ApiException.forbidden("SELF_CORRECTION_FORBIDDEN", "You cannot correct your own attendance");
        }
        if (reason == null || reason.trim().length() < 5) {
            throw ApiException.badRequest("REASON_REQUIRED", "A reason is required for every correction");
        }
        applyCorrection(rec, arrival, departure, reason.trim(), null, version);
        return query.get(recordId);
    }

    private void applyCorrection(AttendanceRecordView rec, LocalDateTime arrival, LocalDateTime departure, String reason,
                                 Long requestId, int version) {
        if (departure != null && arrival == null) {
            throw ApiException.badRequest("ARRIVAL_REQUIRED", "A departure needs an arrival time");
        }
        if (arrival != null && departure != null && departure.isBefore(arrival)) {
            throw ApiException.badRequest("INVALID_DEPARTURE", "Departure cannot be earlier than arrival");
        }
        validatePlausible(rec.workDate(), arrival, departure);
        EmployeeInfo emp = directory.get(rec.employeeId());
        Shift shift = new Shift(rec.workDate(), rec.scheduledStart(), rec.scheduledEnd());
        boolean closed = AttendanceCalculator.isClosed(shift, settings.getInt(SettingsService.CLOSE_AFTER), LocalDateTime.now(clock));
        Integer late = arrival == null ? null : AttendanceCalculator.lateMinutes(arrival, rec.scheduledStart(), emp.graceMinutes());
        Integer early = departure == null ? null : AttendanceCalculator.earlyLeaveMinutes(departure, rec.scheduledEnd());
        Integer worked = arrival != null && departure != null ? AttendanceCalculator.workedMinutes(arrival, departure) : null;
        String status = AttendanceCalculator.status(arrival, departure, late == null ? 0 : late, closed);
        if (Objects.equals(arrival, rec.arrivalTime()) && Objects.equals(departure, rec.departureTime())) {
            throw ApiException.badRequest("NO_CHANGE", "The new times are the same as the recorded ones");
        }
        long userId = CurrentUser.get().userId();
        // the trigger trg_rec_guard_update only lets times change inside this authorized transaction
        jdbc.execute("SET @correction_allowed = 1");
        try {
            int n = jdbc.update("""
                    UPDATE attendance_records SET arrival_time = ?, departure_time = ?, status = ?, late_minutes = ?,
                           early_leave_minutes = ?, worked_minutes = ?, is_corrected = TRUE
                    WHERE record_id = ? AND version = ?""",
                    arrival == null ? null : Timestamp.valueOf(arrival), departure == null ? null : Timestamp.valueOf(departure),
                    status, late, early, worked, rec.recordId(), version);
            if (n == 0) {
                throw ApiException.conflict("STALE_RECORD", "The record was changed by someone else. Reload it and try again");
            }
        } finally {
            jdbc.execute("SET @correction_allowed = 0");
        }
        jdbc.update("""
                INSERT INTO attendance_corrections (record_id, request_id, old_arrival, old_departure, old_status, old_late_minutes,
                        new_arrival, new_departure, new_status, new_late_minutes, reason, corrected_by, corrected_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                rec.recordId(), requestId, rec.arrivalTime() == null ? null : Timestamp.valueOf(rec.arrivalTime()),
                rec.departureTime() == null ? null : Timestamp.valueOf(rec.departureTime()), rec.status(), rec.lateMinutes(),
                arrival == null ? null : Timestamp.valueOf(arrival), departure == null ? null : Timestamp.valueOf(departure),
                status, late, abbreviate(reason, 1000), userId, Timestamp.valueOf(LocalDateTime.now(clock)));
        String change = fmt(rec.arrivalTime()) + "–" + fmt(rec.departureTime()) + " (" + rec.status() + ") → "
                + fmt(arrival) + "–" + fmt(departure) + " (" + status + ")";
        audit.log("ATTENDANCE_CORRECTED", "ATTENDANCE", rec.recordId(), rec.employeeId() + " " + rec.workDate() + ": "
                + change + ". Reason: " + abbreviate(reason, 300));
        events.publish(AttendanceEvent.of(AttendanceEventType.RECORD_CORRECTED, LocalDateTime.now(clock))
                .employee(emp.employeeId(), emp.fullName(), emp.departmentId(), emp.departmentName())
                .record(rec.recordId()).request(requestId)
                .message("Record of " + rec.workDate() + " corrected: " + change).build());
    }

    private void createCorrectedRecord(EmployeeInfo emp, LocalDate day, LocalDateTime arrival, LocalDateTime departure,
                                       String reason, long requestId) {
        if (arrival == null) {
            throw ApiException.badRequest("ARRIVAL_REQUIRED", "There is no record for this day: give at least the arrival time");
        }
        if (departure != null && departure.isBefore(arrival)) {
            throw ApiException.badRequest("INVALID_DEPARTURE", "Departure cannot be earlier than arrival");
        }
        Shift shift = AttendanceCalculator.shiftFor(day, emp.start(), emp.end());
        boolean closed = AttendanceCalculator.isClosed(shift, settings.getInt(SettingsService.CLOSE_AFTER), LocalDateTime.now(clock));
        int late = AttendanceCalculator.lateMinutes(arrival, shift.start(), emp.graceMinutes());
        Integer early = departure == null ? null : AttendanceCalculator.earlyLeaveMinutes(departure, shift.end());
        Integer worked = departure == null ? null : AttendanceCalculator.workedMinutes(arrival, departure);
        String status = AttendanceCalculator.status(arrival, departure, late, closed);
        GeneratedKeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO attendance_records (employee_id, work_date, schedule_id, scheduled_start, scheduled_end,
                        arrival_time, departure_time, status, late_minutes, early_leave_minutes, worked_minutes, source, is_corrected)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'HR_CORRECTION', TRUE)""", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, emp.employeeId());
            ps.setObject(2, day);
            ps.setString(3, emp.scheduleId());
            ps.setTimestamp(4, Timestamp.valueOf(shift.start()));
            ps.setTimestamp(5, Timestamp.valueOf(shift.end()));
            ps.setTimestamp(6, Timestamp.valueOf(arrival));
            ps.setTimestamp(7, departure == null ? null : Timestamp.valueOf(departure));
            ps.setString(8, status);
            ps.setInt(9, late);
            ps.setObject(10, early);
            ps.setObject(11, worked);
            return ps;
        }, kh);
        long id = kh.getKey().longValue();
        jdbc.update("""
                INSERT INTO attendance_corrections (record_id, request_id, old_status, new_arrival, new_departure, new_status,
                        new_late_minutes, reason, corrected_by, corrected_at)
                VALUES (?, ?, 'NONE', ?, ?, ?, ?, ?, ?, ?)""", id, requestId, Timestamp.valueOf(arrival),
                departure == null ? null : Timestamp.valueOf(departure), status, late, abbreviate(reason, 1000),
                CurrentUser.get().userId(), Timestamp.valueOf(LocalDateTime.now(clock)));
        audit.log("ATTENDANCE_CREATED", "ATTENDANCE", id, emp.employeeId() + " " + day + " created by correction: "
                + fmt(arrival) + "–" + fmt(departure));
    }

    private static void validatePlausible(LocalDate day, LocalDateTime arrival, LocalDateTime departure) {
        LocalDateTime min = day.minusDays(1).atStartOfDay();
        LocalDateTime max = day.plusDays(2).atStartOfDay();
        for (LocalDateTime t : new LocalDateTime[] {arrival, departure}) {
            if (t != null && (t.isBefore(min) || !t.isBefore(max))) {
                throw ApiException.badRequest("INVALID_TIME", "Times must be on " + day + " (or the next day for night shifts)");
            }
        }
    }

    // ------------------------------------------------------------------ queries

    public CorrectionRequestView get(long id) {
        return jdbc.query(SELECT + " WHERE q.request_id = ?", MAPPER, id).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Correction request"));
    }

    public CorrectionRequestView getScoped(long id) {
        CorrectionRequestView r = get(id);
        AppUserDetails u = CurrentUser.get();
        if (u.isHr() || r.employeeId().equals(u.employeeId())
                || (u.departmentScope() != null && u.departmentScope().equals(r.departmentId()))) {
            return r;
        }
        throw ApiException.forbidden("OUT_OF_SCOPE", "You cannot see this request");
    }

    public PageResponse<CorrectionRequestView> search(String status, String employeeId, String departmentId, String q,
                                                      int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) { where.append(" AND q.status = ?"); args.add(status); }
        if (employeeId != null && !employeeId.isBlank()) { where.append(" AND q.employee_id = ?"); args.add(employeeId); }
        if (departmentId != null && !departmentId.isBlank()) { where.append(" AND e.department_id = ?"); args.add(departmentId); }
        if (q != null && !q.isBlank()) {
            where.append(" AND (e.full_name LIKE ? OR q.employee_id LIKE ? OR q.reason LIKE ?)");
            for (int i = 0; i < 3; i++) args.add("%" + q.trim() + "%");
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM correction_requests q JOIN employees e ON e.employee_id = q.employee_id"
                + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add(page * size);
        List<CorrectionRequestView> items = jdbc.query(SELECT + where
                + " ORDER BY (q.status = 'PENDING') DESC, q.submitted_at DESC LIMIT ? OFFSET ?", MAPPER, pageArgs.toArray());
        return new PageResponse<>(items, page, size, total == null ? 0 : total);
    }

    public Map<String, Long> counts() {
        Map<String, Long> m = new java.util.LinkedHashMap<>();
        jdbc.query("SELECT status, COUNT(*) FROM correction_requests GROUP BY status",
                rs -> { m.put(rs.getString(1), rs.getLong(2)); });
        return m;
    }

    private static LocalDateTime ts(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }

    private static String fmt(LocalDateTime t) {
        return t == null ? "—" : t.format(HM);
    }

    private static String abbreviate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
