package dz.pointage.attendance;

import dz.pointage.audit.AuditService;
import dz.pointage.common.ApiException;
import dz.pointage.config.AppProperties;
import dz.pointage.security.CryptoService;
import dz.pointage.security.CurrentUser;
import dz.pointage.settings.SettingsService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hybrid check-in, part 1: proof that the employee is in the office without extra hardware.
 *
 * <p>An IT administrator registers each company PC once, from that PC's browser. The server stores only
 * the SHA-256 of a random 256-bit token; the browser keeps the token in an HttpOnly cookie. A check-in
 * is accepted only when (1) the request comes from a company network and (2) the browser carries the
 * token of an active workstation, and (3) for a personal PC, the employee is the PC's assigned user.
 */
@Service
public class WorkstationService {
    public static final String COOKIE = "WS_TOKEN";

    private final JdbcTemplate jdbc;
    private final SettingsService settings;
    private final CryptoService crypto;
    private final AuditService audit;
    private final AppProperties props;
    private final Clock clock;

    public WorkstationService(JdbcTemplate jdbc, SettingsService settings, CryptoService crypto, AuditService audit,
                              AppProperties props, Clock clock) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.crypto = crypto;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
    }

    public record Workstation(long id, String name, String location, String assignedEmployeeId,
                              String assignedEmployeeName, boolean active, String registeredBy,
                              LocalDateTime registeredAt, LocalDateTime lastSeenAt, String lastIp) {}

    /** What the employee dashboard shows about "this computer". */
    public record BrowserStatus(boolean registered, Long workstationId, String name, String location,
                                String assignedEmployeeId, boolean allowedForMe, boolean networkAllowed,
                                boolean workstationRequired, String clientIp, String reason) {}

    private static final RowMapper<Workstation> MAPPER = (rs, i) -> new Workstation(rs.getLong("workstation_id"),
            rs.getString("name"), rs.getString("location"), rs.getString("assigned_employee_id"),
            rs.getString("assigned_name"), rs.getBoolean("active"), rs.getString("registered_by_name"),
            rs.getTimestamp("registered_at").toLocalDateTime(),
            rs.getTimestamp("last_seen_at") == null ? null : rs.getTimestamp("last_seen_at").toLocalDateTime(),
            rs.getString("last_ip"));

    private static final String SELECT = """
            SELECT w.*, e.full_name AS assigned_name, u.username AS registered_by_name
            FROM workstations w
            LEFT JOIN employees e ON e.employee_id = w.assigned_employee_id
            LEFT JOIN user_accounts u ON u.user_id = w.registered_by
            """;

    public List<Workstation> list() {
        return jdbc.query(SELECT + " ORDER BY w.name", MAPPER);
    }

    public Workstation get(long id) {
        return jdbc.query(SELECT + " WHERE w.workstation_id = ?", MAPPER, id).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Workstation"));
    }

    private Optional<Workstation> fromRequest(HttpServletRequest req) {
        if (req.getCookies() == null) return Optional.empty();
        for (Cookie c : req.getCookies()) {
            if (COOKIE.equals(c.getName()) && c.getValue() != null && c.getValue().length() >= 32) {
                return jdbc.query(SELECT + " WHERE w.token_hash = ?", MAPPER, CryptoService.sha256Hex(c.getValue()))
                        .stream().findFirst();
            }
        }
        return Optional.empty();
    }

    public BrowserStatus browserStatus(HttpServletRequest req, String employeeId) {
        String ip = req.getRemoteAddr();
        boolean required = settings.getBoolean(SettingsService.REQUIRE_WORKSTATION);
        boolean network = settings.isAllowedNetwork(ip);
        Optional<Workstation> ws = fromRequest(req);
        String reason = null;
        boolean allowed;
        if (!network) {
            allowed = false;
            reason = "This computer is not on the company network.";
        } else if (ws.isEmpty() || !ws.get().active()) {
            allowed = !required;
            if (required) reason = ws.isEmpty() ? "This computer is not a registered company workstation."
                    : "This workstation has been deactivated.";
        } else if (ws.get().assignedEmployeeId() != null && !ws.get().assignedEmployeeId().equals(employeeId)) {
            allowed = !required;
            if (required) reason = "This workstation is assigned to another employee.";
        } else {
            allowed = true;
        }
        if (ws.isPresent()) {
            Workstation w = ws.get();
            return new BrowserStatus(true, w.id(), w.name(), w.location(), w.assignedEmployeeId(), allowed, network, required, ip, reason);
        }
        return new BrowserStatus(false, null, null, null, null, allowed, network, required, ip, reason);
    }

    /**
     * Returns the workstation id to store on the attendance record (null when workstations are not
     * required and the browser is not registered), or throws 403 with a precise code.
     */
    public Long verifyForCheckIn(HttpServletRequest req, String employeeId) {
        BrowserStatus s = browserStatus(req, employeeId);
        if (!s.networkAllowed()) {
            throw ApiException.forbidden("NETWORK_NOT_ALLOWED", s.reason() + " Check-in is only possible from the office.");
        }
        if (!s.allowedForMe()) {
            String code = !s.registered() ? "WORKSTATION_REQUIRED"
                    : s.assignedEmployeeId() != null && !s.assignedEmployeeId().equals(employeeId)
                            ? "WORKSTATION_NOT_ASSIGNED" : "WORKSTATION_INACTIVE";
            throw ApiException.forbidden(code, s.reason() + " Use your office computer or a shared office workstation.");
        }
        if (s.workstationId() != null && s.allowedForMe()) {
            jdbc.update("UPDATE workstations SET last_seen_at = ?, last_ip = ? WHERE workstation_id = ?",
                    Timestamp.valueOf(LocalDateTime.now(clock)), s.clientIp(), s.workstationId());
            return s.workstationId();
        }
        return null;
    }

    @Transactional
    public Workstation register(String name, String location, String assignedEmployeeId, boolean bindThisBrowser,
                                HttpServletRequest req, HttpServletResponse res) {
        if (name == null || name.isBlank()) throw ApiException.badRequest("NAME_REQUIRED", "Enter the computer name");
        String token = crypto.randomToken(32);
        GeneratedKeyHolder kh = new GeneratedKeyHolder();
        long userId = CurrentUser.get().userId();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO workstations (name, location, token_hash, assigned_employee_id, registered_by, registered_at)
                    VALUES (?, ?, ?, ?, ?, ?)""", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, name.trim());
            ps.setString(2, location == null || location.isBlank() ? null : location.trim());
            ps.setString(3, CryptoService.sha256Hex(token));
            ps.setString(4, assignedEmployeeId == null || assignedEmployeeId.isBlank() ? null : assignedEmployeeId.trim().toUpperCase());
            ps.setLong(5, userId);
            ps.setTimestamp(6, Timestamp.valueOf(LocalDateTime.now(clock)));
            return ps;
        }, kh);
        long id = kh.getKey().longValue();
        if (bindThisBrowser) setCookie(res, token);
        audit.log("WORKSTATION_REGISTERED", "WORKSTATION", id, "name=" + name.trim()
                + (assignedEmployeeId == null || assignedEmployeeId.isBlank() ? ", shared" : ", assigned to " + assignedEmployeeId)
                + (bindThisBrowser ? ", bound to this browser (" + req.getRemoteAddr() + ")" : ""));
        return get(id);
    }

    /** Re-binds an existing workstation to the current browser (new token; the old browser loses it). */
    @Transactional
    public Workstation bindThisBrowser(long id, HttpServletRequest req, HttpServletResponse res) {
        get(id);
        String token = crypto.randomToken(32);
        jdbc.update("UPDATE workstations SET token_hash = ? WHERE workstation_id = ?", CryptoService.sha256Hex(token), id);
        setCookie(res, token);
        audit.log("WORKSTATION_BOUND", "WORKSTATION", id, "bound to browser at " + req.getRemoteAddr());
        return get(id);
    }

    @Transactional
    public Workstation update(long id, String name, String location, String assignedEmployeeId, Boolean active) {
        Workstation old = get(id);
        jdbc.update("UPDATE workstations SET name = ?, location = ?, assigned_employee_id = ?, active = ? WHERE workstation_id = ?",
                name == null || name.isBlank() ? old.name() : name.trim(),
                location == null ? old.location() : location.isBlank() ? null : location.trim(),
                assignedEmployeeId == null ? old.assignedEmployeeId()
                        : assignedEmployeeId.isBlank() ? null : assignedEmployeeId.trim().toUpperCase(),
                active == null ? old.active() : active, id);
        Workstation now = get(id);
        audit.log("WORKSTATION_UPDATED", "WORKSTATION", id, "name=" + now.name() + ", assigned="
                + now.assignedEmployeeId() + ", active=" + now.active());
        return now;
    }

    private void setCookie(HttpServletResponse res, String token) {
        ResponseCookie c = ResponseCookie.from(COOKIE, token).httpOnly(true).secure(props.security().secureCookies())
                .sameSite("Strict").path("/api").maxAge(Duration.ofDays(5 * 365)).build();
        res.addHeader("Set-Cookie", c.toString());
    }
}
