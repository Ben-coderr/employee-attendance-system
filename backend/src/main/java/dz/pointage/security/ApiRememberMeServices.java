package dz.pointage.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.rememberme.PersistentTokenBasedRememberMeServices;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;

/**
 * "Remember me" with rotating persistent tokens (series + token, stored in persistent_logins).
 * The JSON login sets a request attribute instead of a form parameter.
 */
public class ApiRememberMeServices extends PersistentTokenBasedRememberMeServices {
    public static final String REMEMBER_ATTRIBUTE = "dz.pointage.rememberMe";

    public ApiRememberMeServices(String key, UserDetailsService uds, PersistentTokenRepository repo) {
        super(key, uds, repo);
    }

    @Override
    protected boolean rememberMeRequested(HttpServletRequest request, String parameter) {
        return Boolean.TRUE.equals(request.getAttribute(REMEMBER_ATTRIBUTE));
    }
}
