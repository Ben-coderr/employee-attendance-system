package dz.pointage.security;

import dz.pointage.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Static helpers to read the authenticated user and the client IP. */
public final class CurrentUser {
    private CurrentUser() {}

    public static Optional<AppUserDetails> find() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a != null && a.getPrincipal() instanceof AppUserDetails u) return Optional.of(u);
        return Optional.empty();
    }

    public static AppUserDetails get() {
        return find().orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Please sign in"));
    }

    /** The employee profile of the current user, required for check-in and personal pages. */
    public static String employeeId() {
        AppUserDetails u = get();
        if (u.employeeId() == null) {
            throw ApiException.badRequest("NO_EMPLOYEE_PROFILE", "This account is not linked to an employee");
        }
        return u.employeeId();
    }

    public static String clientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest r = attrs.getRequest();
            return r.getRemoteAddr();
        }
        return null;
    }
}
