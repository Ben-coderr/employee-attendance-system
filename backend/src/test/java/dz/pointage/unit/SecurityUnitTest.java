package dz.pointage.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.pointage.common.ApiException;
import dz.pointage.config.AppProperties;
import dz.pointage.security.AuthService;
import dz.pointage.security.CryptoService;
import dz.pointage.security.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SecurityUnitTest {
    private static final String KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    private CryptoService crypto() {
        return new CryptoService(new AppProperties("Africa/Algiers", KEY, null, null, null, null));
    }

    @Test
    @DisplayName("UT-09 AES-256-GCM: encrypted personal data decrypts back, never stored in clear")
    void encryptRoundTrip() {
        CryptoService c = crypto();
        String enc = c.encrypt("0550 12 34 56");
        assertThat(enc).doesNotContain("0550");
        assertThat(c.decrypt(enc)).isEqualTo("0550 12 34 56");
        assertThat(c.encrypt("same")).isNotEqualTo(c.encrypt("same"));
        assertThat(c.encrypt(null)).isNull();
    }

    @Test
    @DisplayName("UT-10 AES-256-GCM: a modified ciphertext is rejected (GCM authentication tag)")
    void tamperDetected() {
        CryptoService c = crypto();
        String enc = c.encrypt("secret");
        // flip one bit of a real byte (changing a Base64 character could hit padding bits only)
        byte[] raw = java.util.Base64.getDecoder().decode(enc);
        raw[raw.length - 20] ^= 0x01; // inside the ciphertext, before the 16-byte tag
        assertThat(c.decrypt(java.util.Base64.getEncoder().encodeToString(raw))).isEqualTo("[unreadable]");
    }

    @Test
    @DisplayName("UT-11 password policy: 10+ characters, letters and digits, not the username")
    void passwordPolicy() {
        AuthService.checkPasswordPolicy("Pointage2026", "e0001");
        assertThatThrownBy(() -> AuthService.checkPasswordPolicy("short1", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> AuthService.checkPasswordPolicy("onlyletterspassword", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> AuthService.checkPasswordPolicy("12345678901", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> AuthService.checkPasswordPolicy("admin2026xyz", "admin")).isInstanceOf(ApiException.class);
    }

    @Test
    @DisplayName("UT-12 role mapping from the dataset job titles")
    void roles() {
        assertThat(Role.fromJobTitle("HR Manager")).isEqualTo(Role.HR_MANAGER);
        assertThat(Role.fromJobTitle("HR Assistant")).isEqualTo(Role.HR_ASSISTANT);
        assertThat(Role.fromJobTitle("HR Officer")).isEqualTo(Role.HR_ASSISTANT);
        assertThat(Role.fromJobTitle("System Administrator")).isEqualTo(Role.IT_ADMIN);
        assertThat(Role.fromJobTitle("Accountant")).isEqualTo(Role.EMPLOYEE);
        assertThat(Role.fromJobTitle("IT Support")).isEqualTo(Role.EMPLOYEE);
    }

    @Test
    @DisplayName("UT-13 tokens are hashed with SHA-256")
    void sha() {
        assertThat(CryptoService.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
