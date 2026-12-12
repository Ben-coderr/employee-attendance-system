package dz.pointage.observer;

import dz.pointage.notification.NotificationService;
import dz.pointage.security.Role;
import java.util.List;
import org.springframework.stereotype.Component;

/** Concrete observer for company management (and IT for imports): daily summaries and data imports. */
@Component
public class CompanyAdministratorObserver implements AttendanceObserver {
    private final NotificationService notifications;

    public CompanyAdministratorObserver(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Override
    public void update(AttendanceEvent e) {
        switch (e.type()) {
            case DAY_CLOSED -> notifications.notifyRoles(List.of(Role.MANAGEMENT, Role.HR_MANAGER), e.type().name(), "INFO",
                    "Daily attendance summary", e.message(), "/dashboard?date=" + e.data().getOrDefault("date", ""));
            case IMPORT_COMPLETED -> notifications.notifyRoles(List.of(Role.MANAGEMENT, Role.IT_ADMIN, Role.HR_MANAGER),
                    e.type().name(), "SUCCESS", "Attendance data imported", e.message(), "/import");
            default -> { }
        }
    }
}
