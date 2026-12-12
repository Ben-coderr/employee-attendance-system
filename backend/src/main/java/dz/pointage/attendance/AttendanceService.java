package dz.pointage.attendance;

import dz.pointage.attendance.AttendanceCalculator.Shift;
import dz.pointage.audit.AuditService;
import dz.pointage.common.ApiException;
import dz.pointage.observer.AttendanceEvent;
import dz.pointage.observer.AttendanceEventPublisher;
import dz.pointage.observer.AttendanceEventType;
import dz.pointage.organization.EmployeeDirectory;
import dz.pointage.organization.EmployeeDirectory.EmployeeInfo;
import dz.pointage.security.CurrentUser;
import dz.pointage.settings.SettingsService;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Check-in and check-out (hybrid model): the employee is signed in to the web application AND the
 * request comes from a registered company workstation on the company network. Time comes from the
 * server clock only.
 */
@Service
public class AttendanceService {
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final EmployeeDirectory directory;
    private final WorkstationService workstations;
    private final SettingsService settings;
    private final AttendanceEventPublisher events;
    private final AuditService audit;
    private final Clock clock;

    public AttendanceService(JdbcTemplate jdbc, TransactionTemplate tx, EmployeeDirectory directory,
                             WorkstationService workstations, SettingsService settings, AttendanceEventPublisher events,
                             AuditService audit, Clock clock) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.directory = directory;
        this.workstations = workstations;
        this.settings = settings;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    public record CheckResult(String message, AttendanceRecordView record) {}

    // ------------------------------------------------------------------ check-in

    public CheckResult checkIn(HttpServletRequest req) {
        String employeeId = CurrentUser.employeeId();
        EmployeeInfo emp = directory.get(employeeId);
        if (!emp.active()) throw ApiException.forbidden("EMPLOYEE_INACTIVE", "This employee profile is inactive");
        Long wsId = verifyWorkstation(req, emp, "check-in");
        LocalDateTime now = LocalDateTime.now(clock);

        Shift shift = shiftForCheckIn(emp, now);
        if (!settings.isWorkingDay(shift.workDate())) {
            throw ApiException.conflict("NOT_A_WORKING_DAY", shift.workDate().getDayOfWeek()
                    .getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " is not a working day");
        }

        AttendanceRecordView saved = tx.execute(status -> {
            Optional<AttendanceRecordView> existing = findForUpdate(emp.employeeId(), shift.workDate(), emp.scheduleId());
            if (existing.isPresent()) {
                AttendanceRecordView r = existing.get();
                if (r.arrivalTime() != null) {
                    throw ApiException.conflict("ALREADY_CHECKED_IN", "You already checked in today at "
                            + r.arrivalTime().format(HM));
                }
                throw ApiException.conflict("DAY_CLOSED", "This day is already closed. Submit a correction request");
            }
            int late = AttendanceCalculator.lateMinutes(now, shift.start(), emp.graceMinutes());
            long id;
            try {
                id = insertRecord(emp, shift, now, late, wsId);
            } catch (DuplicateKeyException e) { // double click / two tabs at the same moment
                throw ApiException.conflict("ALREADY_CHECKED_IN", "You already checked in for this shift");
            }
            audit.log("ATTENDANCE_CHECK_IN", "ATTENDANCE", id, emp.employeeId() + " at " + now.format(HM)
                    + (late > 0 ? ", late " + late + " min" : ", on time") + (wsId == null ? "" : ", workstation #" + wsId));
            AttendanceRecordView rec = getRecord(id);
            publish(AttendanceEventType.CHECK_IN, emp, rec, now, "Checked in at " + now.format(HM)
                    + (late > 0 ? " (" + late + " min late)" : " (on time)"));
            if (late > 0) {
                publish(AttendanceEventType.LATE_ARRIVAL, emp, rec, now, "Arrived at " + now.format(HM) + ", "
                        + late + " min after the scheduled " + shift.start().format(HM));
                checkRepeatedLateness(emp, shift.workDate(), rec, now);
            }
            return rec;
        });
        int late = saved.lateMinutes() == null ? 0 : saved.lateMinutes();
        String msg = late > 0
                ? "Checked in at " + saved.arrivalTime().format(HM) + ". You are " + late + " minutes late (scheduled "
                        + shift.start().format(HM) + ")."
                : "Checked in at " + saved.arrivalTime().format(HM) + ". You are on time.";
        return new CheckResult(msg, saved);
    }

    private Shift shiftForCheckIn(EmployeeInfo emp, LocalDateTime now) {
        int early = settings.getInt(SettingsService.EARLY_WINDOW);
        for (LocalDate d : List.of(now.toLocalDate(), now.toLocalDate().minusDays(1))) {
            Shift s = AttendanceCalculator.shiftFor(d, emp.start(), emp.end());
            if (!now.isBefore(s.start().minusMinutes(early)) && now.isBefore(s.end())) return s;
        }
        Shift today = AttendanceCalculator.shiftFor(now.toLocalDate(), emp.start(), emp.end());
        if (now.isBefore(today.start().minusMinutes(early))) {
            throw ApiException.conflict("TOO_EARLY", "Check-in opens at " + today.start().minusMinutes(early).format(HM)
                    + " (your shift starts at " + today.start().format(HM) + ")");
        }
        throw ApiException.conflict("SHIFT_ENDED", "Your shift ended at " + today.end().format(HM)
                + ". If you worked today, submit a correction request");
    }

    private long insertRecord(EmployeeInfo emp, Shift shift, LocalDateTime arrival, int late, Long wsId) {
        GeneratedKeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO attendance_records (employee_id, work_date, schedule_id, scheduled_start, scheduled_end,
                        arrival_time, status, late_minutes, source, checkin_workstation_id)
                    VALUES (?, ?, ?, ?, ?, ?, 'IN_PROGRESS', ?, 'WEB_CHECKIN', ?)""", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, emp.employeeId());
            ps.setObject(2, shift.workDate());
            ps.setString(3, emp.scheduleId());
            ps.setTimestamp(4, Timestamp.valueOf(shift.start()));
            ps.setTimestamp(5, Timestamp.valueOf(shift.end()));
            ps.setTimestamp(6, Timestamp.valueOf(arrival.withNano(0)));
            ps.setInt(7, late);
            if (wsId == null) ps.setNull(8, Types.BIGINT); else ps.setLong(8, wsId);
            return ps;
        }, kh);
        return kh.getKey().longValue();
    }

    private void checkRepeatedLateness(EmployeeInfo emp, LocalDate day, AttendanceRecordView rec, LocalDateTime now) {
        int threshold = settings.getInt(SettingsService.REPEATED_LATE);
        if (threshold <= 0) return;
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM attendance_records WHERE employee_id = ? AND late_minutes > 0
                  AND work_date BETWEEN ? AND ?""", Integer.class, emp.employeeId(), day.withDayOfMonth(1),
                day.withDayOfMonth(day.lengthOfMonth()));
        if (count != null && count == threshold) {
            String month = day.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + day.getYear();
            publish(AttendanceEventType.REPEATED_LATENESS, emp, rec, now, count + " late arrivals in " + month);
        }
    }

    // ------------------------------------------------------------------ check-out

    public CheckResult checkOut(HttpServletRequest req) {
        String employeeId = CurrentUser.employeeId();
        EmployeeInfo emp = directory.get(employeeId);
        if (!emp.active()) throw ApiException.forbidden("EMPLOYEE_INACTIVE", "This employee profile is inactive");
        Long wsId = verifyWorkstation(req, emp, "check-out");
        LocalDateTime now = LocalDateTime.now(clock);

        AttendanceRecordView saved = tx.execute(status -> {
            AttendanceRecordView open = jdbc.query(AttendanceRecordView.SELECT + """
                     WHERE r.employee_id = ? AND r.work_date IN (?, ?) AND r.arrival_time IS NOT NULL
                       AND r.departure_time IS NULL AND r.status = 'IN_PROGRESS'
                     ORDER BY r.work_date DESC LIMIT 1 FOR UPDATE""", AttendanceRecordView.MAPPER,
                    employeeId, now.toLocalDate(), now.toLocalDate().minusDays(1)).stream().findFirst().orElse(null);
            if (open == null) {
                Optional<AttendanceRecordView> today = latestRecord(employeeId, now.toLocalDate());
                if (today.isPresent() && today.get().departureTime() != null) {
                    throw ApiException.conflict("ALREADY_CHECKED_OUT", "You already checked out at "
                            + today.get().departureTime().format(HM));
                }
                if (today.isPresent() && "MISSING_CHECKOUT".equals(today.get().status())) {
                    throw ApiException.conflict("DAY_CLOSED", "This day was closed without a check-out. Submit a correction request");
                }
                throw ApiException.conflict("NOT_CHECKED_IN", "You have not checked in for this shift");
            }
            if (now.isBefore(open.arrivalTime())) { // R6, also enforced by chk_rec_departure_after_arrival
                throw ApiException.badRequest("INVALID_DEPARTURE", "Departure cannot be earlier than arrival");
            }
            LocalDateTime dep = now.withNano(0);
            int early = AttendanceCalculator.earlyLeaveMinutes(dep, open.scheduledEnd());
            int worked = AttendanceCalculator.workedMinutes(open.arrivalTime(), dep);
            int late = open.lateMinutes() == null ? 0 : open.lateMinutes();
            String newStatus = AttendanceCalculator.status(open.arrivalTime(), dep, late, false);
            jdbc.update("""
                    UPDATE attendance_records SET departure_time = ?, status = ?, early_leave_minutes = ?, worked_minutes = ?,
                           checkout_workstation_id = ? WHERE record_id = ?""",
                    Timestamp.valueOf(dep), newStatus, early, worked, wsId, open.recordId());
            audit.log("ATTENDANCE_CHECK_OUT", "ATTENDANCE", open.recordId(), employeeId + " at " + dep.format(HM)
                    + ", worked " + worked / 60 + "h" + String.format("%02d", worked % 60)
                    + (early > 0 ? ", left " + early + " min early" : ""));
            AttendanceRecordView rec = getRecord(open.recordId());
            publish(AttendanceEventType.CHECK_OUT, emp, rec, now, "Checked out at " + dep.format(HM));
            if (early > 0) {
                publish(AttendanceEventType.EARLY_DEPARTURE, emp, rec, now, "Left at " + dep.format(HM) + ", "
                        + early + " min before the scheduled " + open.scheduledEnd().format(HM));
            }
            return rec;
        });
        int early = saved.earlyLeaveMinutes() == null ? 0 : saved.earlyLeaveMinutes();
        int worked = saved.workedMinutes() == null ? 0 : saved.workedMinutes();
        String msg = "Checked out at " + saved.departureTime().format(HM) + ". Worked " + worked / 60 + " h "
                + worked % 60 + " min" + (early > 0 ? ", " + early + " minutes before the end of your shift." : ".");
        return new CheckResult(msg, saved);
    }

    // ------------------------------------------------------------------ helpers

    private Long verifyWorkstation(HttpServletRequest req, EmployeeInfo emp, String what) {
        try {
            return workstations.verifyForCheckIn(req, emp.employeeId());
        } catch (ApiException e) {
            audit.log("CHECKIN_REJECTED", "EMPLOYEE", emp.employeeId(), what + " refused: " + e.code() + " from "
                    + req.getRemoteAddr());
            events.publish(AttendanceEvent.of(AttendanceEventType.CHECKIN_REJECTED, LocalDateTime.now(clock))
                    .employee(emp.employeeId(), emp.fullName(), emp.departmentId(), emp.departmentName())
                    .message(what + " refused (" + e.code() + ") from " + req.getRemoteAddr())
                    .build());
            throw e;
        }
    }

    private Optional<AttendanceRecordView> findForUpdate(String employeeId, LocalDate day, String scheduleId) {
        return jdbc.query(AttendanceRecordView.SELECT + " WHERE r.employee_id = ? AND r.work_date = ? AND r.schedule_id = ? FOR UPDATE",
                AttendanceRecordView.MAPPER, employeeId, day, scheduleId).stream().findFirst();
    }

    private Optional<AttendanceRecordView> latestRecord(String employeeId, LocalDate day) {
        return jdbc.query(AttendanceRecordView.SELECT + " WHERE r.employee_id = ? AND r.work_date IN (?, ?) ORDER BY r.work_date DESC LIMIT 1",
                AttendanceRecordView.MAPPER, employeeId, day, day.minusDays(1)).stream().findFirst();
    }

    public AttendanceRecordView getRecord(long id) {
        return jdbc.query(AttendanceRecordView.SELECT + " WHERE r.record_id = ?", AttendanceRecordView.MAPPER, id)
                .stream().findFirst().orElseThrow(() -> ApiException.notFound("Attendance record"));
    }

    private void publish(AttendanceEventType type, EmployeeInfo emp, AttendanceRecordView rec, LocalDateTime now, String msg) {
        events.publish(AttendanceEvent.of(type, now)
                .employee(emp.employeeId(), emp.fullName(), emp.departmentId(), emp.departmentName())
                .record(rec.recordId()).message(msg)
                .data(Map.of("workDate", rec.workDate().toString(), "status", rec.status()))
                .build());
    }
}
