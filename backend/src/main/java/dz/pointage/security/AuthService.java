package dz.pointage.security;

import dz.pointage.audit.AuditService;
import dz.pointage.common.ApiException;
import dz.pointage.config.AppProperties;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Credential checking with brute-force protection: after N failed attempts the account is locked
 * for a few minutes. Every attempt (success, failure, lock, deactivated) is written to the audit log.
 * Used by the web login and by the TCP socket server.
 */
@Service
public class AuthService {
    /** Compared against when the user does not exist, so timing does not reveal valid usernames. */
    private final String dummyHash;

    private final UserAccountRepository accounts;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final AppProperties props;
    private final Clock clock;

    public AuthService(UserAccountRepository accounts, PasswordEncoder encoder, JdbcTemplate jdbc,
                       AuditService audit, AppProperties props, Clock clock) {
        this.accounts = accounts;
        this.encoder = encoder;
        this.jdbc = jdbc;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
        this.dummyHash = encoder.encode("timing-equalizer-not-a-password");
    }

    public AppUserDetails authenticate(String login, String password, String ip, String channel) {
        if (login == null || login.isBlank() || password == null || password.isEmpty()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid username or password");
        }
        String name = login.trim().toLowerCase();
        var found = accounts.findByLogin(name);
        if (found.isEmpty()) {
            encoder.matches(password, dummyHash);
            audit.logAs(null, name, "LOGIN_FAILURE", "USER", null, channel + ": unknown username", ip);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid username or password");
        }
        var acc = found.get();
        AppUserDetails u = acc.details();
        LocalDateTime now = LocalDateTime.now(clock);

        if (acc.lockedUntil() != null && acc.lockedUntil().isAfter(now)) {
            audit.logAs(u.userId(), u.username(), "LOGIN_LOCKED", "USER", u.userId(), channel + ": account locked", ip);
            throw new ApiException(HttpStatus.LOCKED, "ACCOUNT_LOCKED", "Too many failed attempts. Try again after "
                    + acc.lockedUntil().format(DateTimeFormatter.ofPattern("HH:mm")));
        }
        if (!encoder.matches(password, u.passwordHash())) {
            int attempts = acc.failedAttempts() + 1;
            boolean lock = attempts >= props.security().maxFailedLogins();
            jdbc.update("UPDATE user_accounts SET failed_attempts = ?, locked_until = ? WHERE user_id = ?",
                    lock ? 0 : attempts,
                    lock ? Timestamp.valueOf(now.plusMinutes(props.security().lockMinutes())) : null, u.userId());
            audit.logAs(u.userId(), u.username(), lock ? "LOGIN_LOCKED" : "LOGIN_FAILURE", "USER", u.userId(),
                    channel + ": wrong password (attempt " + attempts + ")" + (lock ? ", account locked" : ""), ip);
            if (lock) {
                throw new ApiException(HttpStatus.LOCKED, "ACCOUNT_LOCKED", "Too many failed attempts. The account is locked for "
                        + props.security().lockMinutes() + " minutes");
            }
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid username or password");
        }
        if (!u.active()) {
            audit.logAs(u.userId(), u.username(), "LOGIN_FAILURE", "USER", u.userId(), channel + ": account deactivated", ip);
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", "This account has been deactivated. Contact the IT administrator");
        }
        jdbc.update("UPDATE user_accounts SET failed_attempts = 0, locked_until = NULL, last_login_at = ? WHERE user_id = ?",
                Timestamp.valueOf(now), u.userId());
        audit.logAs(u.userId(), u.username(), "LOGIN_SUCCESS", "USER", u.userId(), channel, ip);
        return u.withoutPassword();
    }

    /** Password policy: at least 10 characters with letters and digits, not equal to the username. */
    public static void checkPasswordPolicy(String password, String username) {
        if (password == null || password.length() < 10 || !password.matches(".*[A-Za-z].*") || !password.matches(".*\\d.*")) {
            throw ApiException.badRequest("WEAK_PASSWORD", "The password needs at least 10 characters, with letters and digits");
        }
        if (username != null && password.toLowerCase().contains(username.toLowerCase())) {
            throw ApiException.badRequest("WEAK_PASSWORD", "The password must not contain the username");
        }
    }

    public void changePassword(AppUserDetails user, String current, String next) {
        String hash = jdbc.queryForObject("SELECT password_hash FROM user_accounts WHERE user_id = ?", String.class, user.userId());
        if (!encoder.matches(current == null ? "" : current, hash)) {
            audit.log("PASSWORD_CHANGE_FAILED", "USER", user.userId(), "wrong current password");
            throw ApiException.badRequest("WRONG_PASSWORD", "The current password is not correct");
        }
        checkPasswordPolicy(next, user.username());
        if (encoder.matches(next, hash)) {
            throw ApiException.badRequest("SAME_PASSWORD", "Choose a password different from the current one");
        }
        jdbc.update("UPDATE user_accounts SET password_hash = ?, must_change_password = FALSE WHERE user_id = ?",
                encoder.encode(next), user.userId());
        audit.log("PASSWORD_CHANGED", "USER", user.userId(), null);
    }
}
