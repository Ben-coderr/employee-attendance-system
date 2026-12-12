package dz.pointage.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** One row of the legacy Attendance sheet (one employee, one weekday). Arrival/departure may be null. */
public record DailyRecord(String attendanceId, String employeeId, LocalDate date, String scheduledStart,
                          LocalDateTime arrival, LocalDateTime departure, String status,
                          int lateMinutes, int earlyLeaveMinutes, Double workedHours) {
}
