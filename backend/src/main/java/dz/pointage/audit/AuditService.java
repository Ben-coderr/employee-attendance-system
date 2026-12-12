package dz.pointage.audit;

import dz.pointage.common.PageResponse;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.CurrentUser;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Append-only audit trail. Rows are hash-chained by a database trigger and cannot be updated or
 * deleted (triggers trg_audit_no_update / trg_audit_no_delete).
 */
@Service
public class AuditService {
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public AuditService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Records an action by the current user (or "system" when nobody is signed in). */
    public void log(String action, String entityType, Object entityId, String details) {
        AppUserDetails u = CurrentUser.find().orElse(null);
        write(u == null ? null : u.userId(), u == null ? "system" : u.username(), action, entityType, entityId, details,
                CurrentUser.clientIp());
    }

    public void logAs(Long userId, String username, String action, String entityType, Object entityId,
                      String details, String ip) {
        write(userId, username == null ? "anonymous" : username, action, entityType, entityId, details, ip);
    }

    private void write(Long userId, String username, String action, String entityType, Object entityId,
                       String details, String ip) {
        String d = details == null ? null : details.length() > 2000 ? details.substring(0, 1997) + "..." : details;
        String name = username.length() > 50 ? username.substring(0, 50) : username;
        jdbc.update("""
                INSERT INTO audit_logs (occurred_at, actor_user_id, actor_username, action, entity_type, entity_id,
                                        details, ip_address, prev_hash, row_hash)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, '', '')""",
                Timestamp.valueOf(LocalDateTime.now(clock).truncatedTo(java.time.temporal.ChronoUnit.MILLIS)),
                userId, name, action, entityType, entityId == null ? null : String.valueOf(entityId), d, ip);
    }

    public record AuditEntry(long id, LocalDateTime occurredAt, Long actorUserId, String actorUsername, String action,
                             String entityType, String entityId, String details, String ipAddress) {}

    public PageResponse<AuditEntry> search(LocalDate from, LocalDate to, String action, String actor, String q,
                                           String entityType, String entityId, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (from != null) { where.append(" AND occurred_at >= ?"); args.add(Timestamp.valueOf(from.atStartOfDay())); }
        if (to != null) { where.append(" AND occurred_at < ?"); args.add(Timestamp.valueOf(to.plusDays(1).atStartOfDay())); }
        if (action != null && !action.isBlank()) { where.append(" AND action = ?"); args.add(action); }
        if (actor != null && !actor.isBlank()) { where.append(" AND actor_username LIKE ?"); args.add("%" + actor.trim() + "%"); }
        if (entityType != null && !entityType.isBlank()) { where.append(" AND entity_type = ?"); args.add(entityType); }
        if (entityId != null && !entityId.isBlank()) { where.append(" AND entity_id = ?"); args.add(entityId); }
        if (q != null && !q.isBlank()) {
            where.append(" AND (details LIKE ? OR entity_id LIKE ?)");
            args.add("%" + q.trim() + "%");
            args.add("%" + q.trim() + "%");
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add(page * size);
        List<AuditEntry> items = jdbc.query("""
                SELECT audit_id, occurred_at, actor_user_id, actor_username, action, entity_type, entity_id, details, ip_address
                FROM audit_logs""" + where + " ORDER BY audit_id DESC LIMIT ? OFFSET ?",
                (rs, i) -> new AuditEntry(rs.getLong(1), rs.getTimestamp(2).toLocalDateTime(),
                        (Long) rs.getObject(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7),
                        rs.getString(8), rs.getString(9)),
                pageArgs.toArray());
        return new PageResponse<>(items, page, size, total == null ? 0 : total);
    }

    public List<String> actions() {
        return jdbc.queryForList("SELECT DISTINCT action FROM audit_logs ORDER BY action", String.class);
    }

    /**
     * Recomputes every row hash with the trigger's formula (detects edited rows) and follows the chain from
     * the genesis hash through prev_hash links (detects deleted or inserted rows).
     */
    public Map<String, Object> verifyChain() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT audit_id, prev_hash, row_hash,
                       SHA2(CONCAT_WS('|', prev_hash, DATE_FORMAT(occurred_at, '%Y-%m-%d %H:%i:%s.%f'), actor_username,
                            action, IFNULL(entity_type, ''), IFNULL(entity_id, ''), IFNULL(details, '')), 256) AS calc
                FROM audit_logs ORDER BY audit_id""");
        Map<String, Map<String, Object>> byPrev = new java.util.HashMap<>();
        for (Map<String, Object> r : rows) {
            if (!r.get("row_hash").equals(r.get("calc"))) {
                return Map.of("chainValid", false, "rowsChecked", rows.size(), "firstBrokenId", r.get("audit_id"),
                        "reason", "row content was modified");
            }
            if (byPrev.put((String) r.get("prev_hash"), r) != null) {
                return Map.of("chainValid", false, "rowsChecked", rows.size(), "firstBrokenId", r.get("audit_id"),
                        "reason", "chain fork");
            }
        }
        String head = jdbc.queryForObject("SELECT last_hash FROM audit_chain_head WHERE id = 1", String.class);
        String cursor = "0".repeat(64);
        int linked = 0;
        while (byPrev.containsKey(cursor)) {
            cursor = (String) byPrev.get(cursor).get("row_hash");
            linked++;
        }
        if (linked != rows.size() || !cursor.equals(head)) {
            return Map.of("chainValid", false, "rowsChecked", rows.size(), "linkedRows", linked,
                    "reason", "a row is missing or was inserted outside the application");
        }
        return Map.of("chainValid", true, "rowsChecked", rows.size());
    }
}
