package dz.pointage.observer;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * An immutable event passed from the Subject to every Observer.
 *
 * @param employeeId  employee concerned (null for company-level events such as DAY_CLOSED)
 * @param targetUserId user account concerned (e.g. the employee who submitted a correction request)
 */
public record AttendanceEvent(AttendanceEventType type, LocalDateTime occurredAt, String employeeId,
                              String employeeName, String departmentId, String departmentName, Long recordId,
                              Long requestId, Long targetUserId, String message, Map<String, Object> data) {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public AttendanceEvent {
        data = data == null ? Map.of() : Map.copyOf(data);
    }

    public static Builder of(AttendanceEventType type, LocalDateTime at) {
        return new Builder(type, at);
    }

    /** One line of the TCP protocol: NOTIFICATION|TYPE|time|employee|department|message */
    public String toSocketLine() {
        return String.join("|", "NOTIFICATION", type.name(), occurredAt.format(TIME),
                employeeId == null ? "-" : employeeId + " " + (employeeName == null ? "" : employeeName),
                departmentName == null ? "-" : departmentName,
                message == null ? "" : message.replace('|', '/').replace('\n', ' '));
    }

    public static final class Builder {
        private final AttendanceEventType type;
        private final LocalDateTime at;
        private String employeeId, employeeName, departmentId, departmentName, message;
        private Long recordId, requestId, targetUserId;
        private Map<String, Object> data = Map.of();

        private Builder(AttendanceEventType type, LocalDateTime at) {
            this.type = type;
            this.at = at;
        }

        public Builder employee(String id, String name, String deptId, String deptName) {
            this.employeeId = id;
            this.employeeName = name;
            this.departmentId = deptId;
            this.departmentName = deptName;
            return this;
        }
        public Builder record(Long id) { this.recordId = id; return this; }
        public Builder request(Long id) { this.requestId = id; return this; }
        public Builder targetUser(Long id) { this.targetUserId = id; return this; }
        public Builder message(String m) { this.message = m; return this; }
        public Builder data(Map<String, Object> d) { this.data = d; return this; }

        public AttendanceEvent build() {
            return new AttendanceEvent(type, at, employeeId, employeeName, departmentId, departmentName, recordId,
                    requestId, targetUserId, message, data);
        }
    }
}
