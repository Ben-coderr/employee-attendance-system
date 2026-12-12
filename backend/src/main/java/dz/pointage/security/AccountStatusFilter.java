package dz.pointage.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Re-checks the account on every API call: a session ends immediately when IT deactivates the
 * account or changes its role (no stale permissions until logout).
 */
public class AccountStatusFilter extends OncePerRequestFilter {
    private final JdbcTemplate jdbc;

    public AccountStatusFilter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !uri.startsWith("/api/") || uri.equals("/api/auth/login") || uri.equals("/api/auth/csrf")
                || uri.equals("/api/auth/logout");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppUserDetails u) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT active, role_code, must_change_password FROM user_accounts WHERE user_id = ?", u.userId());
            boolean valid = !rows.isEmpty() && Boolean.TRUE.equals(asBool(rows.get(0).get("active")))
                    && u.role().name().equals(rows.get(0).get("role_code"));
            if (!valid) {
                SecurityContextHolder.clearContext();
                HttpSession s = req.getSession(false);
                if (s != null) s.invalidate();
                res.setStatus(401);
                res.setContentType("application/json");
                res.getWriter().write("{\"status\":401,\"code\":\"SESSION_REVOKED\",\"message\":"
                        + "\"Your account was changed or deactivated. Please sign in again\"}");
                return;
            }
            boolean authEndpoint = req.getRequestURI().startsWith("/api/auth/");   // me and change-password stay open
            if (!authEndpoint && Boolean.TRUE.equals(asBool(rows.get(0).get("must_change_password")))) {
                res.setStatus(403);
                res.setContentType("application/json");
                res.getWriter().write("{\"status\":403,\"code\":\"PASSWORD_CHANGE_REQUIRED\",\"message\":"
                        + "\"Please choose a new password first\"}");
                return;
            }
        }
        chain.doFilter(req, res);
    }

    private static Boolean asBool(Object o) {
        if (o instanceof Boolean b) return b;
        if (o instanceof Number n) return n.intValue() != 0;
        return Boolean.FALSE;
    }
}
