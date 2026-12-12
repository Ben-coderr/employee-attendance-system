package dz.pointage.observer;

import dz.pointage.notification.NotificationService;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Concrete observer for department managers: only events of their own department. */
@Component
public class DepartmentManagerObserver implements AttendanceObserver {
    private static final Set<AttendanceEventType> INTERESTS = EnumSet.of(AttendanceEventType.LATE_ARRIVAL,
            AttendanceEventType.EARLY_DEPARTURE, AttendanceEventType.MISSING_CHECKOUT, AttendanceEventType.ABSENCE,
            AttendanceEventType.REPEATED_LATENESS, AttendanceEventType.LEAVE_APPROVED);

    private final NotificationService notifications;

    public DepartmentManagerObserver(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Override
    public void update(AttendanceEvent e) {
        if (!INTERESTS.contains(e.type()) || e.departmentId() == null) return;
        String severity = switch (e.type()) {
            case ABSENCE, REPEATED_LATENESS -> "WARNING";
            case MISSING_CHECKOUT -> "WARNING";
            default -> "INFO";
        };
        String title = switch (e.type()) {
            case LATE_ARRIVAL -> "Late arrival in your team";
            case EARLY_DEPARTURE -> "Early departure in your team";
            case MISSING_CHECKOUT -> "Missing check-out in your team";
            case ABSENCE -> "Absence in your team";
            case LEAVE_APPROVED -> "Approved leave in your team";
            default -> "Repeated lateness in your team";
        };
        notifications.notifyDepartmentManagers(e.departmentId(), e.type().name(), severity, title,
                e.employeeName() + " (" + e.employeeId() + "): " + e.message(),
                e.type() == AttendanceEventType.LEAVE_APPROVED ? "/leave" : "/attendance?employeeId=" + e.employeeId());
    }
}
