package dz.pointage.observer;

import dz.pointage.notification.NotificationService;
import dz.pointage.security.Role;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Concrete observer for the HR department (HR Manager and HR Assistants): notified of missing
 * check-outs, repeated lateness, correction and leave requests and check-in attempts from unknown computers.
 */
@Component
public class HRObserver implements AttendanceObserver {
    private static final Set<AttendanceEventType> INTERESTS = EnumSet.of(AttendanceEventType.MISSING_CHECKOUT,
            AttendanceEventType.REPEATED_LATENESS, AttendanceEventType.CORRECTION_SUBMITTED,
            AttendanceEventType.CHECKIN_REJECTED, AttendanceEventType.LEAVE_SUBMITTED);

    private final NotificationService notifications;

    public HRObserver(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Override
    public void update(AttendanceEvent e) {
        if (!INTERESTS.contains(e.type())) return;
        String who = e.employeeName() + " (" + e.employeeId() + ", " + e.departmentName() + ")";
        switch (e.type()) {
            case MISSING_CHECKOUT -> notifications.notifyRoles(Role.HR, e.type().name(), "WARNING",
                    "Missing check-out", who + ": " + e.message(), "/attendance?status=MISSING_CHECKOUT");
            case REPEATED_LATENESS -> notifications.notifyRoles(Role.HR, e.type().name(), "WARNING",
                    "Repeated lateness", who + ": " + e.message(), "/reports?tab=lateness");
            case CORRECTION_SUBMITTED -> notifications.notifyRoles(Role.HR, e.type().name(), "INFO",
                    "New correction request", who + ": " + e.message(), "/corrections?status=PENDING");
            case LEAVE_SUBMITTED -> notifications.notifyRoles(Role.HR, e.type().name(), "INFO",
                    "New leave request", who + ": " + e.message(), "/leave?status=PENDING");
            case CHECKIN_REJECTED -> notifications.notifyRoles(Role.HR, e.type().name(), "DANGER",
                    "Check-in refused", who + ": " + e.message(), "/audit?action=CHECKIN_REJECTED");
            default -> { }
        }
    }
}
