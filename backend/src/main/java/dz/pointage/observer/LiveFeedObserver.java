package dz.pointage.observer;

import dz.pointage.notification.SseHub;
import dz.pointage.security.Role;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Concrete observer that pushes attendance activity to open dashboards in real time (SSE):
 * HR and management see everything, a department manager only their department.
 */
@Component
public class LiveFeedObserver implements AttendanceObserver {
    private static final Set<AttendanceEventType> FEED = EnumSet.of(AttendanceEventType.CHECK_IN,
            AttendanceEventType.CHECK_OUT, AttendanceEventType.LATE_ARRIVAL, AttendanceEventType.EARLY_DEPARTURE,
            AttendanceEventType.MISSING_CHECKOUT, AttendanceEventType.ABSENCE, AttendanceEventType.RECORD_CORRECTED,
            AttendanceEventType.CHECKIN_REJECTED);

    private final SseHub sse;

    public LiveFeedObserver(SseHub sse) {
        this.sse = sse;
    }

    @Override
    public void update(AttendanceEvent e) {
        if (!FEED.contains(e.type())) return;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", e.type().name());
        payload.put("occurredAt", e.occurredAt().toString());
        payload.put("employeeId", e.employeeId());
        payload.put("employeeName", e.employeeName());
        payload.put("departmentId", e.departmentId());
        payload.put("departmentName", e.departmentName());
        payload.put("recordId", e.recordId());
        payload.put("message", e.message());
        sse.broadcast(u -> u.isCompanyWide()
                || (u.role() == Role.DEPT_MANAGER && e.departmentId() != null && e.departmentId().equals(u.managedDepartmentId())),
                "activity", payload);
    }
}
