package dz.pointage.observer;

import dz.pointage.notification.NotificationService;
import org.springframework.stereotype.Component;

/** Concrete observer for the employee concerned: decisions on their requests, corrections, reminders. */
@Component
public class EmployeeObserver implements AttendanceObserver {
    private final NotificationService notifications;

    public EmployeeObserver(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Override
    public void update(AttendanceEvent e) {
        switch (e.type()) {
            case CORRECTION_APPROVED -> notifications.notifyEmployee(e.employeeId(), e.type().name(), "SUCCESS",
                    "Correction request approved", e.message(), "/my/requests");
            case CORRECTION_REJECTED -> notifications.notifyEmployee(e.employeeId(), e.type().name(), "DANGER",
                    "Correction request rejected", e.message(), "/my/requests");
            case LEAVE_APPROVED -> notifications.notifyEmployee(e.employeeId(), e.type().name(), "SUCCESS",
                    "Leave approved", e.message(), "/my/leave");
            case LEAVE_REJECTED -> notifications.notifyEmployee(e.employeeId(), e.type().name(), "DANGER",
                    "Leave rejected", e.message(), "/my/leave");
            case RECORD_CORRECTED -> {
                if (e.requestId() == null) { // corrections from a request are already announced above
                    notifications.notifyEmployee(e.employeeId(), e.type().name(), "INFO",
                            "Your attendance record was corrected", e.message(), "/my/attendance");
                }
            }
            case MISSING_CHECKOUT -> notifications.notifyEmployee(e.employeeId(), e.type().name(), "WARNING",
                    "You did not check out", e.message() + " Submit a correction request with your real departure time.",
                    "/my/requests?new=1");
            default -> { }
        }
    }
}
