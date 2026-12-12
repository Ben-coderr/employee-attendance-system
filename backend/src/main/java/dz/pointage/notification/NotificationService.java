package dz.pointage.notification;

import dz.pointage.common.ApiException;
import dz.pointage.common.PageResponse;
import dz.pointage.security.Role;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;

/** Notification centre: stored per recipient, pushed live over SSE, marked as read by the user. */
@Service
public class NotificationService {
    private final JdbcTemplate jdbc;
    private final SseHub sse;
    private final Clock clock;

    public NotificationService(JdbcTemplate jdbc, SseHub sse, Clock clock) {
        this.jdbc = jdbc;
        this.sse = sse;
        this.clock = clock;
    }

    public record Notification(long id, String type, String severity, String title, String message, String link,
                               boolean read, LocalDateTime createdAt) {}

    public void notifyUser(long userId, String type, String severity, String title, String message, String link) {
        LocalDateTime now = LocalDateTime.now(clock);
        GeneratedKeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO notifications (recipient_user_id, type, severity, title, message, link, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)""", Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, userId);
            ps.setString(2, type);
            ps.setString(3, severity);
            ps.setString(4, title.length() > 150 ? title.substring(0, 150) : title);
            ps.setString(5, message.length() > 1000 ? message.substring(0, 1000) : message);
            ps.setString(6, link);
            ps.setTimestamp(7, Timestamp.valueOf(now));
            return ps;
        }, kh);
        long id = kh.getKey() == null ? 0 : kh.getKey().longValue();
        sse.sendToUser(userId, "notification", new Notification(id, type, severity, title, message, link, false, now));
    }

    /** All active accounts having one of these roles. */
    public void notifyRoles(Collection<Role> roles, String type, String severity, String title, String message, String link) {
        if (roles.isEmpty()) return;
        String in = String.join(",", roles.stream().map(r -> "'" + r.name() + "'").toList());
        jdbc.queryForList("SELECT user_id FROM user_accounts WHERE active = TRUE AND role_code IN (" + in + ")", Long.class)
                .forEach(id -> notifyUser(id, type, severity, title, message, link));
    }

    /** Department managers of a department (the designated manager + any DEPT_MANAGER of that department). */
    public void notifyDepartmentManagers(String departmentId, String type, String severity, String title,
                                         String message, String link) {
        if (departmentId == null) return;
        jdbc.queryForList("""
                SELECT DISTINCT u.user_id FROM user_accounts u
                LEFT JOIN employees e ON e.employee_id = u.employee_id
                WHERE u.active = TRUE AND u.role_code = 'DEPT_MANAGER'
                  AND (u.employee_id = (SELECT manager_employee_id FROM departments WHERE department_id = ?)
                       OR (e.department_id = ? AND NOT EXISTS (SELECT 1 FROM departments d2
                                                              WHERE d2.manager_employee_id = u.employee_id)))""",
                Long.class, departmentId, departmentId)
                .forEach(id -> notifyUser(id, type, severity, title, message, link));
    }

    public void notifyEmployee(String employeeId, String type, String severity, String title, String message, String link) {
        if (employeeId == null) return;
        jdbc.queryForList("SELECT user_id FROM user_accounts WHERE active = TRUE AND employee_id = ?", Long.class, employeeId)
                .forEach(id -> notifyUser(id, type, severity, title, message, link));
    }

    public PageResponse<Notification> list(long userId, boolean unreadOnly, int page, int size) {
        String where = " WHERE recipient_user_id = ?" + (unreadOnly ? " AND is_read = FALSE" : "");
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM notifications" + where, Long.class, userId);
        List<Notification> items = jdbc.query("""
                SELECT notification_id, type, severity, title, message, link, is_read, created_at
                FROM notifications""" + where + " ORDER BY notification_id DESC LIMIT ? OFFSET ?",
                (rs, i) -> new Notification(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getString(6), rs.getBoolean(7), rs.getTimestamp(8).toLocalDateTime()),
                userId, size, page * size);
        return new PageResponse<>(new ArrayList<>(items), page, size, total == null ? 0 : total);
    }

    public long unreadCount(long userId) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE recipient_user_id = ? AND is_read = FALSE",
                Long.class, userId);
        return n == null ? 0 : n;
    }

    /** Only the recipient can mark a notification as read. */
    public void markRead(long userId, long notificationId) {
        int n = jdbc.update("UPDATE notifications SET is_read = TRUE, read_at = ? WHERE notification_id = ? AND recipient_user_id = ?",
                Timestamp.valueOf(LocalDateTime.now(clock)), notificationId, userId);
        if (n == 0) throw ApiException.notFound("Notification");
    }

    public Map<String, Object> markAllRead(long userId) {
        int n = jdbc.update("UPDATE notifications SET is_read = TRUE, read_at = ? WHERE recipient_user_id = ? AND is_read = FALSE",
                Timestamp.valueOf(LocalDateTime.now(clock)), userId);
        return Map.of("updated", n);
    }
}
