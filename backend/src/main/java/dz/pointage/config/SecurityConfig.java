package dz.pointage.config;

import dz.pointage.audit.AuditService;
import dz.pointage.security.AccountStatusFilter;
import dz.pointage.security.ApiRememberMeServices;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.UserAccountRepository;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.rememberme.JdbcTokenRepositoryImpl;
import org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationFilter;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

/**
 * Session cookie authentication (HttpOnly, SameSite=Lax) + CSRF double-submit cookie for the React app.
 * Every /api endpoint needs a signed-in user; role checks are done on the backend with @PreAuthorize
 * and by department/employee scoping in the services (front-end checks are only cosmetic).
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder(AppProperties props) {
        return new BCryptPasswordEncoder(props.security().bcryptStrength());
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new DelegatingSecurityContextRepository(new RequestAttributeSecurityContextRepository(),
                new HttpSessionSecurityContextRepository());
    }

    @Bean
    public CookieCsrfTokenRepository csrfTokenRepository(AppProperties props) {
        CookieCsrfTokenRepository repo = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repo.setCookieCustomizer(c -> c.sameSite("Strict").secure(props.security().secureCookies()));
        return repo;
    }

    @Bean
    public UserDetailsService userDetailsService(UserAccountRepository accounts) {
        return username -> accounts.findByLogin(username)
                .map(a -> (AppUserDetails) a.details().withoutPassword())
                .orElseThrow(() -> new UsernameNotFoundException("unknown"));
    }

    @Bean
    public ApiRememberMeServices rememberMeServices(AppProperties props, UserDetailsService uds, DataSource ds) {
        String key = props.security().rememberMeKey();
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("APP_REMEMBER_KEY is not set (any long random string)");
        }
        JdbcTokenRepositoryImpl repo = new JdbcTokenRepositoryImpl();
        repo.setDataSource(ds);
        ApiRememberMeServices s = new ApiRememberMeServices(key, uds, repo);
        s.setTokenValiditySeconds(14 * 24 * 3600);
        s.setUseSecureCookie(props.security().secureCookies());
        s.setCookieName("REMEMBER_ME");
        return s;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, CookieCsrfTokenRepository csrfRepo,
                                           ApiRememberMeServices rememberMe, SecurityContextRepository contextRepo,
                                           JdbcTemplate jdbc, AuditService audit) throws Exception {
        http
            .csrf(c -> c.csrfTokenRepository(csrfRepo).csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
            .securityContext(c -> c.securityContextRepository(contextRepo))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/auth/login", "/api/auth/csrf", "/api/health").permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll())
            .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .rememberMe(r -> r.rememberMeServices(rememberMe))
            .logout(l -> l.logoutUrl("/api/auth/logout")
                .addLogoutHandler((req, res, auth) -> {
                    if (auth != null && auth.getPrincipal() instanceof AppUserDetails u) {
                        audit.logAs(u.userId(), u.username(), "LOGOUT", "USER", u.userId(), null, req.getRemoteAddr());
                    }
                })
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.OK))
                .deleteCookies("JSESSIONID", "REMEMBER_ME"))
            .sessionManagement(s -> s.sessionFixation(f -> f.changeSessionId()))
            .headers(h -> h
                .frameOptions(f -> f.deny())
                .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN))
                .contentSecurityPolicy(c -> c.policyDirectives(
                    "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; "
                    + "script-src 'self'; connect-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'")))
            .addFilterAfter(new AccountStatusFilter(jdbc), RememberMeAuthenticationFilter.class);
        return http.build();
    }
}
