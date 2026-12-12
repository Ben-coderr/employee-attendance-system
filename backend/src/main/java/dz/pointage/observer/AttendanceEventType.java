package dz.pointage.observer;

/** Important attendance events published by the Subject (TP7). */
public enum AttendanceEventType {
    CHECK_IN,
    LATE_ARRIVAL,
    CHECK_OUT,
    EARLY_DEPARTURE,
    MISSING_CHECKOUT,
    ABSENCE,
    REPEATED_LATENESS,
    CHECKIN_REJECTED,
    CORRECTION_SUBMITTED,
    CORRECTION_APPROVED,
    CORRECTION_REJECTED,
    RECORD_CORRECTED,
    LEAVE_SUBMITTED,
    LEAVE_APPROVED,
    LEAVE_REJECTED,
    DAY_CLOSED,
    IMPORT_COMPLETED
}
