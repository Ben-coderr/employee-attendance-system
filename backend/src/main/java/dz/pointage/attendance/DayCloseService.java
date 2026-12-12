package dz.pointage.attendance;

import dz.pointage.attendance.AttendanceCalculator.Shift;
import dz.pointage.audit.AuditService;
import dz.pointage.leave.LeaveCalendar;
import dz.pointage.observer.AttendanceEvent;
import dz.pointage.observer.AttendanceEventPublisher;
import dz.pointage.observer.AttendanceEventType;
import dz.pointage.organization.EmployeeDirectory;
import dz.pointage.organization.EmployeeDirectory.EmployeeInfo;
import dz.pointage.settings.SettingsService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Closes each working day per employee, only after that employee's shift is over
 * (scheduled end + attendance.close_after_minutes):
 * <ul>
 *   <li>no arrival at all → an ABSENT record (no time is invented);</li>
 *   <li>arrival but no departure → MISSING_CHECKOUT (the departure stays empty; it can only be
 *       filled through a correction).</li>
 * </ul>
 * Nobody is marked absent in the morning just because they have not arrived yet. Days before
 * system.live_since (e.g. the imported Excel period) are never touched, and no absence is recorded on the
 * go-live day itself (the system was not available that morning).
 */
@Service
public class DayCloseService {
    private static final Logger log = LoggerFactory.getLogger(DayCloseService.class);
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final EmployeeDirectory directory;
    private final SettingsService settings;
    private final AttendanceEventPublisher events;
    private final AuditService audit;
    private final LeaveCalendar leave;
    private final Clock clock;

    public DayCloseService(JdbcTemplate jdbc, TransactionTemplate tx, EmployeeDirectory directory, SettingsService settings,
                           AttendanceEventPublisher events, AuditService audit, LeaveCalendar leave, Clock clock) {
        this.leave = leave;
        this.jdbc = jdbc;
        this.tx = tx;
        this.directory = directory;
        this.settings = settings;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "${app.day-close.initial-delay-ms:60000}", fixedDelayString = "${app.day-close.interval-ms:300000}")
    public void scheduledRun() {
        try {
            run();
        } catch (RuntimeException e) {
            log.error("Day close failed", e);
        }
    }

    /** Processes every open day from live_since (or the last fully closed day) up to today. */
    public synchronized Map<String, Integer> run() {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate liveSince = settings.getDate(SettingsService.LIVE_SINCE);
        if (liveSince == null) return Map.of();
        LocalDate lastClosed = settings.getDate(SettingsService.LAST_CLOSED);
        LocalDate from = lastClosed == null || lastClosed.isBefore(liveSince) ? liveSince : lastClosed.plusDays(1);
        Map<String, Integer> totals = new HashMap<>();
        for (LocalDate d = from; !d.isAfter(now.toLocalDate()); d = d.plusDays(1)) {
            DayResult r = closeDay(d, now, d.equals(liveSince));
            totals.merge("absent", r.absent, Integer::sum);
            totals.merge("missingCheckout", r.missing, Integer::sum);
            if (r.complete) {
                settings.setInternal(SettingsService.LAST_CLOSED, d.toString(), "system");
                if (r.working) publishDaySummary(d, now);
            } else {
                break; // later days cannot be complete either
            }
        }
        return totals;
    }

    private record DayResult(int absent, int missing, boolean complete, boolean working) {}

    /** On the go-live day the system was not running in the morning: no absence is recorded for it. */
    private DayResult closeDay(LocalDate day, LocalDateTime now, boolean goLiveDay) {
        if (!settings.isWorkingDay(day)) return new DayResult(0, 0, !now.toLocalDate().isBefore(day.plusDays(1)), false);
        int closeAfter = settings.getInt(SettingsService.CLOSE_AFTER);
        List<EmployeeInfo> staff = directory.activeEmployees();
        int absent = 0, missing = 0, onLeave = 0;
        boolean complete = true;
        for (EmployeeInfo e : staff) {
            if (e.hireDate().isAfter(day)) continue;
            Shift shift = AttendanceCalculator.shiftFor(day, e.start(), e.end());
            if (!AttendanceCalculator.isClosed(shift, closeAfter, now)) {
                complete = false;
                continue;
            }
            Integer outcome = tx.execute(s -> closeEmployee(e, shift, now, goLiveDay));
            if (outcome != null && outcome == 1) absent++;
            if (outcome != null && outcome == 2) missing++;
            if (outcome != null && outcome == 3) onLeave++;
        }
        if (absent + missing > 0) {
            audit.logAs(null, "system", "DAY_CLOSE", "DAY", day.toString(), absent + " absent, " + missing
                    + " missing check-out" + (onLeave > 0 ? ", " + onLeave + " on approved leave" : ""), null);
        }
        return new DayResult(absent, missing, complete, true);
    }

    /** @return 0 nothing to do, 1 absence recorded, 2 missing check-out recorded, 3 on approved leave (no absence) */
    private int closeEmployee(EmployeeInfo e, Shift shift, LocalDateTime now, boolean goLiveDay) {
        List<AttendanceRecordView> recs = jdbc.query(AttendanceRecordView.SELECT
                        + " WHERE r.employee_id = ? AND r.work_date = ? FOR UPDATE", AttendanceRecordView.MAPPER,
                e.employeeId(), shift.workDate());
        if (recs.isEmpty() && goLiveDay) return 0;
        if (recs.isEmpty() && leave.approvedLeave(e.employeeId(), shift.workDate()) != null) return 3;
        if (recs.isEmpty()) {
            jdbc.update("""
                    INSERT INTO attendance_records (employee_id, work_date, schedule_id, scheduled_start, scheduled_end,
                                                    status, source)
                    VALUES (?, ?, ?, ?, ?, 'ABSENT', 'SYSTEM_CLOSE')""",
                    e.employeeId(), shift.workDate(), e.scheduleId(), Timestamp.valueOf(shift.start()),
                    Timestamp.valueOf(shift.end()));
            Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            events.publish(AttendanceEvent.of(AttendanceEventType.ABSENCE, now)
                    .employee(e.employeeId(), e.fullName(), e.departmentId(), e.departmentName()).record(id)
                    .message("No check-in on " + shift.workDate() + " (shift " + shift.start().format(HM) + "–"
                            + shift.end().format(HM) + ")").build());
            return 1;
        }
        int result = 0;
        for (AttendanceRecordView r : recs) {
            if ("IN_PROGRESS".equals(r.status())) {
                jdbc.update("UPDATE attendance_records SET status = 'MISSING_CHECKOUT' WHERE record_id = ?", r.recordId());
                events.publish(AttendanceEvent.of(AttendanceEventType.MISSING_CHECKOUT, now)
                        .employee(e.employeeId(), e.fullName(), e.departmentId(), e.departmentName()).record(r.recordId())
                        .message("Checked in at " + r.arrivalTime().format(HM) + " on " + r.workDate()
                                + " but never checked out.").build());
                result = 2;
            }
        }
        return result;
    }

    private void publishDaySummary(LocalDate day, LocalDateTime now) {
        Map<String, Object> c = jdbc.queryForMap("""
                SELECT COUNT(*) AS total, COALESCE(SUM(arrival_time IS NOT NULL), 0) AS present,
                       COALESCE(SUM(late_minutes > 0), 0) AS late, COALESCE(SUM(status = 'ABSENT'), 0) AS absent,
                       COALESCE(SUM(status = 'MISSING_CHECKOUT'), 0) AS missing
                FROM attendance_records WHERE work_date = ?""", day);
        long total = ((Number) c.get("total")).longValue();
        if (total == 0) return;
        long present = ((Number) c.get("present")).longValue();
        String msg = String.format("%s: %d present of %d (%.1f%%), %s late, %s absent, %s missing check-out", day, present,
                total, 100.0 * present / total, c.get("late"), c.get("absent"), c.get("missing"));
        events.publish(AttendanceEvent.of(AttendanceEventType.DAY_CLOSED, now).message(msg)
                .data(Map.of("date", day.toString())).build());
    }
}
