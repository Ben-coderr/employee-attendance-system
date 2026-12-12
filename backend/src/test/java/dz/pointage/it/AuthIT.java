package dz.pointage.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import dz.pointage.support.IntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuthIT extends IntegrationTest {

    @Test
    @DisplayName("AUTH-01 valid login returns the user, role and department")
    void validLogin() throws Exception {
        Res r = tryLogin("e0001", PASSWORD);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.text("role")).isEqualTo("EMPLOYEE");
        assertThat(r.text("employeeId")).isEqualTo("E0001");
        assertThat(r.text("departmentId")).isEqualTo("D12");
        assertThat(r.body().has("passwordHash")).isFalse();
    }

    @Test
    @DisplayName("AUTH-02 wrong password and unknown user give the same generic error")
    void invalidLogin() throws Exception {
        Res wrong = tryLogin("e0001", "WrongPass2026");
        Res unknown = tryLogin("nobody", "WrongPass2026");
        assertThat(wrong.status()).isEqualTo(401);
        assertThat(unknown.status()).isEqualTo(401);
        assertThat(wrong.code()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(wrong.text("message")).isEqualTo(unknown.text("message"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs WHERE action = 'LOGIN_FAILURE'", Integer.class)).isPositive();
    }

    @Test
    @DisplayName("AUTH-03 deactivated employee cannot sign in")
    void deactivated() throws Exception {
        Res r = tryLogin("e0065", PASSWORD);           // E0065 is Inactive in the dataset: no account at all
        assertThat(r.status()).isEqualTo(401);
        Browser hr = login(accountWithRole("HR_MANAGER", 0));
        String acc = spareAccount(0);
        assertThat(hr.post("/api/employees/" + acc.toUpperCase() + "/deactivate", null).status()).isEqualTo(200);
        Res after = tryLogin(acc, PASSWORD);
        assertThat(after.status()).isIn(401, 403);
        assertThat(hr.post("/api/employees/" + acc.toUpperCase() + "/activate", null).status()).isEqualTo(200);
    }

    @Test
    @DisplayName("AUTH-04 account locked after 5 failed attempts, even with the right password")
    void lockout() throws Exception {
        for (int i = 0; i < 5; i++) tryLogin(spareAccount(1), "WrongPass2026");
        Res r = tryLogin(spareAccount(1), PASSWORD);
        assertThat(r.status()).isEqualTo(423);
        assertThat(r.code()).isEqualTo("ACCOUNT_LOCKED");
        // the IT administrator unlocks it
        Long id = jdbc.queryForObject("SELECT user_id FROM user_accounts WHERE username = ?", Long.class, spareAccount(1));
        assertThat(admin().post("/api/users/" + id + "/unlock", null).status()).isEqualTo(200);
        assertThat(tryLogin(spareAccount(1), PASSWORD).status()).isEqualTo(200);
    }

    @Test
    @DisplayName("AUTH-05 protected API without a session returns 401")
    void unauthorized() throws Exception {
        assertThat(anonymousGet("/api/attendance").status()).isEqualTo(401);
        assertThat(anonymousGet("/api/dashboard/overview").status()).isEqualTo(401);
        assertThat(anonymousGet("/api/health").status()).isEqualTo(200);
    }

    @Test
    @DisplayName("AUTH-06 state-changing request without CSRF token is refused")
    void csrf() throws Exception {
        Browser b = login(spareAccount(2));
        Res r = call(post("/api/attendance/check-in").session(b.session).contentType(MediaType.APPLICATION_JSON).content("{}"));
        assertThat(r.status()).isEqualTo(403);
    }

    @Test
    @DisplayName("AUTH-07 password change: policy enforced, old password stops working")
    void changePassword() throws Exception {
        Browser b = login(spareAccount(3));
        assertThat(b.post("/api/auth/change-password", Map.of("currentPassword", PASSWORD, "newPassword", "short")).status())
                .isEqualTo(400);
        assertThat(b.post("/api/auth/change-password", Map.of("currentPassword", "nope", "newPassword", "NewSecret2026")).code())
                .isEqualTo("WRONG_PASSWORD");
        assertThat(b.post("/api/auth/change-password", Map.of("currentPassword", PASSWORD, "newPassword", "NewSecret2026")).status())
                .isEqualTo(200);
        assertThat(tryLogin(spareAccount(3), PASSWORD).status()).isEqualTo(401);
        assertThat(tryLogin(spareAccount(3), "NewSecret2026").status()).isEqualTo(200);
        String hash = jdbc.queryForObject("SELECT password_hash FROM user_accounts WHERE username = ?", String.class, spareAccount(3));
        assertThat(hash).startsWith("$2").doesNotContain("NewSecret2026");
    }

    @Test
    @DisplayName("AUTH-08 a deactivated account loses its open session immediately")
    void sessionRevoked() throws Exception {
        Browser b = login(spareAccount(4));
        assertThat(b.get("/api/auth/me").status()).isEqualTo(200);
        Long id = jdbc.queryForObject("SELECT user_id FROM user_accounts WHERE username = ?", Long.class, spareAccount(4));
        assertThat(admin().post("/api/users/" + id + "/deactivate", null).status()).isEqualTo(200);
        assertThat(b.get("/api/auth/me").status()).isIn(401, 403);
        assertThat(admin().post("/api/users/" + id + "/activate", null).status()).isEqualTo(200);
    }

    @Test
    @DisplayName("AUTH-09 forced password change blocks the API until the password is changed")
    void forcedChange() throws Exception {
        Browser it = admin();
        Long id = jdbc.queryForObject("SELECT user_id FROM user_accounts WHERE username = ?", Long.class, spareAccount(5));
        Res reset = it.post("/api/users/" + id + "/reset-password", null);
        assertThat(reset.status()).isEqualTo(200);
        String temp = reset.text("temporaryPassword");
        assertThat(temp).isNotBlank();
        Browser b = login(spareAccount(5), temp);
        assertThat(b.get("/api/dashboard/me").code()).isEqualTo("PASSWORD_CHANGE_REQUIRED");
        assertThat(b.post("/api/auth/change-password", Map.of("currentPassword", temp, "newPassword", "Changed2026ok")).status())
                .isEqualTo(200);
        assertThat(b.get("/api/dashboard/me").status()).isEqualTo(200);
    }
}
