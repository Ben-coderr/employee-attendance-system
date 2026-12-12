package dz.pointage.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final AuthService auth;
    private final SecurityContextRepository contextRepo;
    private final CookieCsrfTokenRepository csrfRepo;
    private final ApiRememberMeServices rememberMe;
    private final UserAccountRepository accounts;

    public AuthController(AuthService auth, SecurityContextRepository contextRepo, CookieCsrfTokenRepository csrfRepo,
                          ApiRememberMeServices rememberMe, UserAccountRepository accounts) {
        this.auth = auth;
        this.contextRepo = contextRepo;
        this.csrfRepo = csrfRepo;
        this.rememberMe = rememberMe;
        this.accounts = accounts;
    }

    public record LoginRequest(@NotBlank @Size(max = 120) String username, @NotBlank @Size(max = 200) String password,
                               boolean rememberMe) {}

    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(max = 200) String newPassword) {}

    public record MeResponse(long userId, String username, String fullName, Role role, String employeeId,
                             String departmentId, String managedDepartmentId, boolean mustChangePassword) {
        static MeResponse of(AppUserDetails u) {
            return new MeResponse(u.userId(), u.username(), u.fullName(), u.role(), u.employeeId(), u.departmentId(),
                    u.managedDepartmentId(), u.mustChangePassword());
        }
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }

    /** Called once by the browser: makes Spring write the XSRF-TOKEN cookie. */
    @GetMapping("/auth/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/auth/login")
    public MeResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest req, HttpServletResponse res) {
        AppUserDetails user = auth.authenticate(body.username(), body.password(), req.getRemoteAddr(), "WEB");

        // new session id (session fixation protection) and a fresh CSRF token
        if (req.getSession(false) != null) req.changeSessionId();
        var authentication = UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(authentication);
        SecurityContextHolder.setContext(ctx);
        contextRepo.saveContext(ctx, req, res);
        csrfRepo.saveToken(csrfRepo.generateToken(req), req, res);

        if (body.rememberMe()) {
            req.setAttribute(ApiRememberMeServices.REMEMBER_ATTRIBUTE, Boolean.TRUE);
            rememberMe.loginSuccess(req, res, authentication);
        }
        return MeResponse.of(user);
    }

    @GetMapping("/auth/me")
    public MeResponse me() {
        AppUserDetails u = CurrentUser.get();
        // always answer with fresh data (e.g. must_change_password cleared after a change)
        return accounts.findById(u.userId()).map(a -> MeResponse.of(a.details())).orElse(MeResponse.of(u));
    }

    @PostMapping("/auth/change-password")
    public Map<String, String> changePassword(@Valid @RequestBody ChangePasswordRequest body) {
        auth.changePassword(CurrentUser.get(), body.currentPassword(), body.newPassword());
        return Map.of("message", "Password changed");
    }
}
