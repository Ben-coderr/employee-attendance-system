package dz.pointage.attendance;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

/**
 * Pure attendance rules (no database), unit-tested in AttendanceCalculatorTest.
 *
 * <p><b>Lateness policy.</b> The employee's own work schedule is the reference (08:00, 08:30, 06:00 or
 * 14:00 in the dataset; never a universal 08:00). Times are compared to the minute. An arrival up to
 * {@code graceMinutes} after the scheduled start is on time; beyond it, the employee is late by the full
 * number of minutes after the scheduled start. The default grace period is 0, which reproduces the
 * dataset's late_minutes exactly.
 *
 * <p><b>Overnight shifts.</b> A shift whose end time is not after its start time ends the next day.
 */
public final class AttendanceCalculator {
    private AttendanceCalculator() {}

    public record Shift(LocalDate workDate, LocalDateTime start, LocalDateTime end) {}

    public static Shift shiftFor(LocalDate workDate, LocalTime start, LocalTime end) {
        LocalDateTime s = workDate.atTime(start);
        LocalDateTime e = end.isAfter(start) ? workDate.atTime(end) : workDate.plusDays(1).atTime(end);
        return new Shift(workDate, s, e);
    }

    private static long minutes(LocalDateTime from, LocalDateTime to) {
        return Duration.between(from.truncatedTo(ChronoUnit.MINUTES), to.truncatedTo(ChronoUnit.MINUTES)).toMinutes();
    }

    public static int lateMinutes(LocalDateTime arrival, LocalDateTime scheduledStart, int graceMinutes) {
        long m = minutes(scheduledStart, arrival);
        return m > graceMinutes ? (int) m : 0;
    }

    public static int earlyLeaveMinutes(LocalDateTime departure, LocalDateTime scheduledEnd) {
        return (int) Math.max(0, minutes(departure, scheduledEnd));
    }

    public static int workedMinutes(LocalDateTime arrival, LocalDateTime departure) {
        return (int) Math.max(0, minutes(arrival, departure));
    }

    /**
     * Status of a record. Precedence: ABSENT (no arrival), then MISSING_CHECKOUT / IN_PROGRESS
     * (arrival without departure, depending on whether the day is closed), then LATE, then PRESENT.
     * Lateness stays visible through late_minutes even when the status is MISSING_CHECKOUT.
     */
    public static String status(LocalDateTime arrival, LocalDateTime departure, int lateMinutes, boolean dayClosed) {
        if (arrival == null) return "ABSENT";
        if (departure == null) return dayClosed ? "MISSING_CHECKOUT" : "IN_PROGRESS";
        return lateMinutes > 0 ? "LATE" : "PRESENT";
    }

    /** True once the scheduled end plus the closing delay has passed. */
    public static boolean isClosed(Shift shift, int closeAfterMinutes, LocalDateTime now) {
        return !now.isBefore(shift.end().plusMinutes(closeAfterMinutes));
    }
}
