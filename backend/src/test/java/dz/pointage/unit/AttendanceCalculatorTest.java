package dz.pointage.unit;

import static org.assertj.core.api.Assertions.assertThat;

import dz.pointage.attendance.AttendanceCalculator;
import dz.pointage.attendance.AttendanceCalculator.Shift;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Lateness policy: compared with the employee's own schedule, to the minute, grace 0 by default. */
class AttendanceCalculatorTest {
    private static final LocalDate D = LocalDate.of(2026, 10, 14);
    private final Shift day = AttendanceCalculator.shiftFor(D, LocalTime.of(8, 30), LocalTime.of(16, 30));

    @Test
    @DisplayName("UT-01 on time: arrival at the exact start is not late")
    void onTime() {
        assertThat(AttendanceCalculator.lateMinutes(D.atTime(8, 30), day.start(), 0)).isZero();
        assertThat(AttendanceCalculator.lateMinutes(D.atTime(8, 30, 59), day.start(), 0)).isZero();
        assertThat(AttendanceCalculator.lateMinutes(D.atTime(8, 10), day.start(), 0)).isZero();
    }

    @Test
    @DisplayName("UT-02 late: one minute after the start counts as 1 minute late")
    void late() {
        assertThat(AttendanceCalculator.lateMinutes(D.atTime(8, 31), day.start(), 0)).isEqualTo(1);
        assertThat(AttendanceCalculator.lateMinutes(D.atTime(8, 44), day.start(), 0)).isEqualTo(14);
    }

    @Test
    @DisplayName("UT-03 grace period: within grace is on time, beyond grace counts all minutes")
    void grace() {
        assertThat(AttendanceCalculator.lateMinutes(D.atTime(8, 35), day.start(), 5)).isZero();
        assertThat(AttendanceCalculator.lateMinutes(D.atTime(8, 36), day.start(), 5)).isEqualTo(6);
    }

    @Test
    @DisplayName("UT-04 schedules: each employee is compared with their own shift")
    void differentSchedules() {
        Shift early = AttendanceCalculator.shiftFor(D, LocalTime.of(6, 0), LocalTime.of(14, 0));
        Shift afternoon = AttendanceCalculator.shiftFor(D, LocalTime.of(14, 0), LocalTime.of(22, 0));
        LocalDateTime arrival = D.atTime(8, 5);
        assertThat(AttendanceCalculator.lateMinutes(arrival, early.start(), 0)).isEqualTo(125);
        assertThat(AttendanceCalculator.lateMinutes(arrival, afternoon.start(), 0)).isZero();
        assertThat(AttendanceCalculator.lateMinutes(arrival, day.start(), 0)).isZero();
    }

    @Test
    @DisplayName("UT-05 overnight shift ends on the next day")
    void overnight() {
        Shift night = AttendanceCalculator.shiftFor(D, LocalTime.of(22, 0), LocalTime.of(6, 0));
        assertThat(night.end()).isEqualTo(D.plusDays(1).atTime(6, 0));
        assertThat(AttendanceCalculator.workedMinutes(D.atTime(22, 0), D.plusDays(1).atTime(6, 0))).isEqualTo(480);
        assertThat(AttendanceCalculator.lateMinutes(D.plusDays(1).atTime(0, 10), night.start(), 0)).isEqualTo(130);
    }

    @Test
    @DisplayName("UT-06 early departure and worked time")
    void earlyLeave() {
        assertThat(AttendanceCalculator.earlyLeaveMinutes(D.atTime(16, 0), day.end())).isEqualTo(30);
        assertThat(AttendanceCalculator.earlyLeaveMinutes(D.atTime(16, 45), day.end())).isZero();
        assertThat(AttendanceCalculator.workedMinutes(D.atTime(8, 44), D.atTime(16, 45))).isEqualTo(481);
    }

    @Test
    @DisplayName("UT-07 status precedence: ABSENT > MISSING_CHECKOUT/IN_PROGRESS > LATE > PRESENT")
    void status() {
        assertThat(AttendanceCalculator.status(null, null, 0, true)).isEqualTo("ABSENT");
        assertThat(AttendanceCalculator.status(D.atTime(8, 50), null, 20, true)).isEqualTo("MISSING_CHECKOUT");
        assertThat(AttendanceCalculator.status(D.atTime(8, 50), null, 20, false)).isEqualTo("IN_PROGRESS");
        assertThat(AttendanceCalculator.status(D.atTime(8, 50), D.atTime(16, 30), 20, true)).isEqualTo("LATE");
        assertThat(AttendanceCalculator.status(D.atTime(8, 20), D.atTime(16, 30), 0, true)).isEqualTo("PRESENT");
    }

    @Test
    @DisplayName("UT-08 a day is closed only after the scheduled end plus the closing delay")
    void closed() {
        assertThat(AttendanceCalculator.isClosed(day, 120, D.atTime(18, 29))).isFalse();
        assertThat(AttendanceCalculator.isClosed(day, 120, D.atTime(18, 30))).isTrue();
    }
}
