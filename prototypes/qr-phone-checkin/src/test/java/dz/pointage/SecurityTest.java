package dz.pointage;

import dz.pointage.model.AttendanceEvent;
import dz.pointage.model.Category;
import dz.pointage.observer.AuditLogObserver;
import dz.pointage.security.CryptoUtil;
import dz.pointage.security.NonceService;
import dz.pointage.security.RemoteSessionDetector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityTest {

    @Test
    void nonceIsSingleUseBoundToPcAndExpires() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-14T07:00:00Z"));
        NonceService n = new NonceService(clock, 15);
        NonceService.QrToken t = n.issue("PC-001");
        assertEquals(43, t.nonce().length());
        assertEquals(t, NonceService.QrToken.parse(t.payload()));
        assertEquals(NonceService.Result.OK, n.consume("PC-001", t.nonce()));
        assertEquals(NonceService.Result.UNKNOWN_OR_REUSED, n.consume("PC-001", t.nonce()), "replay");

        assertEquals(NonceService.Result.WRONG_PC, n.consume("PC-002", n.issue("PC-001").nonce()));

        NonceService.QrToken old = n.issue("PC-001");
        clock.advance(Duration.ofSeconds(16));
        assertEquals(NonceService.Result.EXPIRED, n.consume("PC-001", old.nonce()), "screenshot sent later");
    }

    @Test
    void signatureBindsEveryField() throws Exception {
        KeyPair kp = CryptoUtil.newDeviceKeyPair();
        String msg = CryptoUtil.scanMessage("PC-001", "nonce", "E0001", "IN");
        String sig = CryptoUtil.sign(kp.getPrivate(), msg);
        assertTrue(CryptoUtil.verify(CryptoUtil.decodePublic(CryptoUtil.encode(kp.getPublic())), msg, sig));
        assertFalse(CryptoUtil.verify(kp.getPublic(), CryptoUtil.scanMessage("PC-001", "nonce", "E0002", "IN"), sig),
                "same signature cannot be reused for a colleague");
        assertFalse(CryptoUtil.verify(kp.getPublic(), CryptoUtil.scanMessage("PC-001", "nonce", "E0001", "OUT"), sig));
        assertFalse(CryptoUtil.verify(CryptoUtil.newDeviceKeyPair().getPublic(), msg, sig), "another phone");
        assertFalse(CryptoUtil.verify(kp.getPublic(), msg, "not-base64!"));
    }

    @Test
    void remoteToolNamesMatchExactly() {
        assertEquals("anydesk", RemoteSessionDetector.executableName("C:\\Program Files\\AnyDesk\\AnyDesk.exe"));
        assertEquals("teamviewer", RemoteSessionDetector.executableName("/Applications/TeamViewer.app/Contents/MacOS/TeamViewer"));
        assertEquals("parsecd", RemoteSessionDetector.executableName("/usr/libexec/parsecd"));   // Apple service, not listed
    }

    @Test
    void auditChainDetectsTampering(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("audit.log");
        AuditLogObserver audit = new AuditLogObserver(f);
        for (int i = 0; i < 3; i++) {
            audit.update(new AttendanceEvent(Category.ADMIN, "E000" + i, null, null, null, null, null,
                    "DEVICE_ADD", 0, null, "TEST", "event " + i));
        }
        assertEquals(-1, AuditLogObserver.verify(f));
        new AuditLogObserver(f).update(new AttendanceEvent(Category.ALERT, "E0009", null, null, null, null, null,
                "BAD_SIGNATURE", 0, null, "TEST", "after restart"));
        assertEquals(-1, AuditLogObserver.verify(f), "chain continues after a restart");

        List<String> lines = Files.readAllLines(f);
        lines.set(1, lines.get(1).replace("event 1", "event X"));
        Files.write(f, lines);
        assertEquals(2, AuditLogObserver.verify(f));
    }
}
