package dz.pointage.security;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Loads accounts for authentication (also used by the TCP server and remember-me). */
@Repository
public class UserAccountRepository {
    private static final String SELECT = """
            SELECT u.user_id, u.username, u.password_hash, u.role_code, u.employee_id, u.active,
                   u.must_change_password, u.locked_until, u.failed_attempts,
                   COALESCE(e.full_name, u.username) AS full_name, e.department_id,
                   (SELECT d.department_id FROM departments d WHERE d.manager_employee_id = u.employee_id
                     ORDER BY d.department_id LIMIT 1) AS managed_department
            FROM user_accounts u LEFT JOIN employees e ON e.employee_id = u.employee_id
            """;

    private final JdbcTemplate jdbc;

    public UserAccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Account(AppUserDetails details, LocalDateTime lockedUntil, int failedAttempts) {}

    public Optional<Account> findByLogin(String login) {
        String l = login == null ? "" : login.trim().toLowerCase();
        List<Account> r = jdbc.query(SELECT + " WHERE u.username = ? OR LOWER(u.email) = ?", this::map, l, l);
        return r.stream().findFirst();
    }

    public Optional<Account> findById(long userId) {
        return jdbc.query(SELECT + " WHERE u.user_id = ?", this::map, userId).stream().findFirst();
    }

    private Account map(ResultSet rs, int i) throws SQLException {
        Timestamp lockedTs = rs.getTimestamp("locked_until");
        LocalDateTime lockedUntil = lockedTs == null ? null : lockedTs.toLocalDateTime();
        Role role = Role.valueOf(rs.getString("role_code"));
        String dept = rs.getString("department_id");
        String managed = rs.getString("managed_department");
        if (role == Role.DEPT_MANAGER && managed == null) managed = dept;
        AppUserDetails d = new AppUserDetails(rs.getLong("user_id"), rs.getString("username"),
                rs.getString("password_hash"), role, rs.getString("employee_id"), rs.getString("full_name"),
                dept, role == Role.DEPT_MANAGER ? managed : null, rs.getBoolean("active"),
                lockedUntil != null && lockedUntil.isAfter(LocalDateTime.now()),
                rs.getBoolean("must_change_password"));
        return new Account(d, lockedUntil, rs.getInt("failed_attempts"));
    }
}
