package dz.pointage.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * The message the Subject (AttendanceServer) pushes to every Observer.
 * Fields that do not apply are null (for example eventType for an ADMIN event).
 */
public record AttendanceEvent(Category category, String employeeId, String employeeLabel,
                              String departmentId, String departmentName, EventType eventType,
                              LocalDateTime time, String status, long lateMinutes,
                              String pcId, String source, String detail) {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** One-line wire format sent through the TCP socket to HR / manager clients. */
    public String toWire() {
        StringBuilder sb = new StringBuilder("NOTIFICATION|").append(category);
        add(sb, "employee", employeeId == null ? null
                : employeeId + (employeeLabel == null ? "" : " (" + employeeLabel + ")"));
        add(sb, "dept", departmentName);
        add(sb, "event", eventType == null ? null : eventType.name());
        add(sb, "time", time == null ? null : time.format(FMT));
        add(sb, "status", status);
        if (lateMinutes > 0) {
            add(sb, "late", lateMinutes + " min");
        }
        add(sb, "via", source == null ? null : source + (pcId == null ? "" : "@" + pcId));
        add(sb, "detail", detail);
        return sb.toString();
    }

    private static void add(StringBuilder sb, String key, String value) {
        if (value != null && !value.isBlank()) {
            sb.append(" | ").append(key).append('=').append(value.replace('|', '/'));
        }
    }
}
