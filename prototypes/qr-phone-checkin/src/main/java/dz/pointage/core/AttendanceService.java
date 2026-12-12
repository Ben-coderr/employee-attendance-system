package dz.pointage.core;

import dz.pointage.data.ExcelAttendanceRepository;
import dz.pointage.model.AttendanceEvent;
import dz.pointage.model.Category;
import dz.pointage.model.Employee;
import dz.pointage.model.EventType;
import dz.pointage.model.WorkShift;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Attendance business rules, independent of the network layer.
 * <ul>
 *   <li>FR-05: lateness is computed from the employee's own shift (4 shifts in the dataset) with a
 *       configurable grace period, using the time given by the server clock.</li>
 *   <li>TP5 R6: a departure cannot be earlier than the arrival.</li>
 *   <li>TP5 R7: one arrival and one departure per employee per day; corrections go through HR.</li>
 * </ul>
 * Accepted events are appended to a CSV ledger (prototype stand-in for the attendance_logs table).
 */
public final class AttendanceService {

    /** Result returned to the client and, when accepted, pushed to the observers. */
    public record Decision(boolean accepted, String message, AttendanceEvent event) {
    }

    private static final class DayState {
        LocalDateTime in;
        LocalDateTime out;
    }

    private final ExcelAttendanceRepository repository;
    private final int graceMinutes;
    private final Path ledger;
    private final Map<String, DayState> days = new HashMap<>();

    public AttendanceService(ExcelAttendanceRepository repository, int graceMinutes, Path ledger) {
        this.repository = repository;
        this.graceMinutes = graceMinutes;
        this.ledger = ledger;
    }

    public Optional<Employee> employee(String id) {
        return repository.findEmployee(id);
    }

    /**
     * Records one event. Synchronized: two scans of the same employee can never both pass the R7 check.
     *
     * @param when   the authoritative time (server clock in production, typed time in TP7 demo mode)
     * @param source QR_SCAN, KIOSK, TP7_CLIENT_TIME...
     */
    public synchronized Decision record(String employeeId, EventType type, LocalDateTime when,
                                        String source, String pcId) {
        Optional<Employee> found = repository.findEmployee(employeeId);
        if (found.isEmpty()) {
            return reject("Unknown employee " + employeeId);
        }
        Employee e = found.get();
        if (!e.active()) {
            return reject("Employee " + e.id() + " is not active");
        }
        WorkShift shift = repository.shiftOf(e).orElseThrow();
        LocalDate day = when.toLocalDate();
        DayState state = days.computeIfAbsent(e.id() + "|" + day, k -> new DayState());

        String status;
        long late = 0;
        switch (type) {
            case IN:
                if (state.in != null) {
                    return reject("R7: " + e.id() + " already checked in at " + state.in.toLocalTime()
                            + " on " + day + " (ask HR for a correction)");
                }
                if (state.out != null && when.isAfter(state.out)) {
                    return reject("R6: arrival after the recorded departure");
                }
                late = Math.max(0, Duration.between(day.atTime(shift.start()), when).toMinutes());
                status = late > graceMinutes ? "LATE" : "ON_TIME";
                state.in = when;
                break;
            case OUT:
                if (state.out != null) {
                    return reject("R7: " + e.id() + " already checked out at " + state.out.toLocalTime());
                }
                if (state.in == null) {
                    return reject("No arrival recorded today for " + e.id() + ": check in first or contact HR");
                }
                if (when.isBefore(state.in)) {
                    return reject("R6: departure " + when.toLocalTime() + " earlier than arrival "
                            + state.in.toLocalTime());
                }
                long early = Math.max(0, Duration.between(when, day.atTime(shift.end())).toMinutes());
                status = early > 0 ? "EARLY_LEAVE (" + early + " min)" : "OK";
                state.out = when;
                break;
            default:
                status = "OK";
        }
        AttendanceEvent event = new AttendanceEvent(Category.ATTENDANCE, e.id(), e.label(), e.departmentId(),
                e.departmentName(), type, when, status, late, pcId, source,
                "shift " + shift.id() + ", grace " + graceMinutes + " min");
        append(event);
        return new Decision(true, "Attendance recorded: " + type + " " + status
                + (late > 0 ? " (" + late + " min after " + shift.start() + ")" : ""), event);
    }

    private static Decision reject(String message) {
        return new Decision(false, message, null);
    }

    private void append(AttendanceEvent ev) {
        if (ledger == null) {
            return;
        }
        try {
            if (ledger.getParent() != null) {
                Files.createDirectories(ledger.getParent());
            }
            boolean header = Files.notExists(ledger);
            String line = (header ? "employee_id,event_type,local_time,status,late_minutes,source,pc_id\n" : "")
                    + String.join(",", ev.employeeId(), ev.eventType().name(), ev.time().toString(),
                    ev.status().replace(',', ' '), String.valueOf(ev.lateMinutes()), ev.source(),
                    ev.pcId() == null ? "" : ev.pcId()) + "\n";
            Files.writeString(ledger, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
