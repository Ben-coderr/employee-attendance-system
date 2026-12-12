package dz.pointage.model;

import java.time.LocalTime;

/** One row of the WorkSchedules sheet. */
public record WorkShift(String id, String name, LocalTime start, LocalTime end, double plannedHours) {
}
