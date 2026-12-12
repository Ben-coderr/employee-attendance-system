package dz.pointage.server;

import dz.pointage.MutableClock;
import dz.pointage.data.ExcelAttendanceRepository;
import dz.pointage.observer.AuditLogObserver;
import dz.pointage.security.CryptoUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end test over real TCP sockets: HR + manager observers, device enrolment, rotating QR,
 * signed scans, replay / rogue-phone / expired-QR attacks, TP7 legacy check-in, audit chain.
 */
class AttendanceServerTest {

    @TempDir
    Path state;
    private AttendanceServer server;
    private int port;
    // 08:40 in Algiers (UTC+1) on a Monday
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-14T07:40:00Z"));

    @BeforeEach
    void start() throws Exception {
        ExcelAttendanceRepository repo = new ExcelAttendanceRepository(Path.of("data/Attendance_Dataset.xlsx"));
        server = new AttendanceServer(repo, state, 5, 15, clock);
        port = server.start(0);
    }

    @AfterEach
    void stop() throws Exception {
        server.stop();
    }

    /** An observer connection that collects pushed lines in the background. */
    private final class Listener implements AutoCloseable {
        final Socket socket;
        final BlockingQueue<String> lines = new LinkedBlockingQueue<>();
        final String welcome;

        Listener(String role) throws Exception {
            socket = new Socket("localhost", port);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8).println(role);
            welcome = in.readLine();
            Thread t = new Thread(() -> {
                try {
                    String l;
                    while ((l = in.readLine()) != null) {
                        lines.add(l);
                    }
                } catch (Exception ignored) {
                    // socket closed
                }
            });
            t.setDaemon(true);
            t.start();
        }

        String next() throws InterruptedException {
            return lines.poll(3, TimeUnit.SECONDS);
        }

        String none() throws InterruptedException {
            return lines.poll(300, TimeUnit.MILLISECONDS);
        }

        @Override
        public void close() throws Exception {
            socket.close();
        }
    }

    private String send(String line) throws Exception {
        return dz.pointage.client.Net.request("localhost", port, line);
    }

    private String scan(KeyPair phone, String emp, String type, String qrResponse) throws Exception {
        String payload = qrResponse.substring(3, qrResponse.lastIndexOf('|'));
        String[] p = payload.split("\\|");
        String sig = CryptoUtil.sign(phone.getPrivate(), CryptoUtil.scanMessage(p[1], p[2], emp, type));
        return send("SCAN|" + emp + "|" + type + "|" + sig + "|" + payload);
    }

    @Test
    void fullQrFlowWithObserversAndAttacks() throws Exception {
        try (Listener hr = new Listener("ROLE|HR");
             Listener procurementMgr = new Listener("ROLE|MANAGER|D12");
             Listener productionMgr = new Listener("ROLE|MANAGER|D06")) {
            assertTrue(hr.welcome.startsWith("REGISTERED|HR"));
            assertTrue(procurementMgr.welcome.startsWith("REGISTERED|Manager"));

            KeyPair phone = CryptoUtil.newDeviceKeyPair();
            String pub = CryptoUtil.encode(phone.getPublic());

            // FR-06: an ordinary employee cannot enrol a phone; HR can; only one active phone
            assertTrue(send("ENROLL|E0002|E0001|My phone|" + pub).startsWith("ERROR|403"));
            assertTrue(send("ENROLL|E0022|E0001|Pixel 7|" + pub).startsWith("OK|"));
            assertTrue(hr.next().contains("DEVICE_ADD"));
            assertTrue(send("ENROLL|E0022|E0001|Second phone|" + pub).contains("already has an active device"));

            // Valid scan at 08:40 for a 08:30 shift: LATE by 10 min, pushed to HR and to Procurement only
            String qr = send("NONCE|PC-001");
            assertTrue(qr.startsWith("QR|PTG1|PC-001|"));
            String r = scan(phone, "E0001", "IN", qr);
            assertTrue(r.startsWith("RESULT|Attendance recorded: IN LATE"), r);
            String hrMsg = hr.next();
            assertTrue(hrMsg.contains("NOTIFICATION|ATTENDANCE") && hrMsg.contains("status=LATE")
                    && hrMsg.contains("late=10 min") && hrMsg.contains("via=QR_SCAN@PC-001"), hrMsg);
            assertNotNull(procurementMgr.next());
            assertNull(productionMgr.none(), "FR-08: other departments see nothing");

            // Replay of the same QR (e.g. screenshot) is refused and raises an alert
            assertTrue(scan(phone, "E0001", "OUT", qr).contains("QR_UNKNOWN_OR_REUSED"));
            assertTrue(hr.next().contains("NOTIFICATION|ALERT"));
            assertNull(procurementMgr.none(), "managers do not receive security alerts");

            // Buddy-punching: a colleague (no enrolled phone) scans for himself -> refused
            assertTrue(scan(CryptoUtil.newDeviceKeyPair(), "E0002", "IN", send("NONCE|PC-001"))
                    .contains("UNREGISTERED_DEVICE"));
            assertTrue(hr.next().contains("UNREGISTERED_DEVICE"));
            // ...or signs E0001's scan with his own phone -> bad signature
            assertTrue(scan(CryptoUtil.newDeviceKeyPair(), "E0001", "OUT", send("NONCE|PC-001"))
                    .contains("BAD_SIGNATURE"));
            hr.next();

            // A QR photographed and used 16 s later is expired
            String stale = send("NONCE|PC-002");
            clock.advance(Duration.ofSeconds(16));
            assertTrue(scan(phone, "E0001", "OUT", stale).contains("QR_EXPIRED"));
            hr.next();

            // R7: second arrival the same day is refused even with a valid QR
            assertTrue(scan(phone, "E0001", "IN", send("NONCE|PC-001")).contains("R7"));

            // Valid departure at 16:45
            clock.advance(Duration.ofHours(8).plusMinutes(5));
            assertTrue(scan(phone, "E0001", "OUT", send("NONCE|PC-001")).startsWith("RESULT|Attendance recorded: OUT OK"));
            assertTrue(hr.next().contains("event=OUT"));

            // HR revokes a lost phone: the next scan with it is refused
            assertTrue(send("REVOKE|E0001|E0001|self-revoke").startsWith("ERROR|403"));
            assertTrue(send("REVOKE|E0022|E0001|Phone lost").startsWith("OK|"));
            assertTrue(hr.next().contains("DEVICE_REVOKE"));
            clock.advance(Duration.ofDays(1));
            assertTrue(scan(phone, "E0001", "IN", send("NONCE|PC-001")).contains("UNREGISTERED_DEVICE"));

            // FR-02: workstation reports a remote session
            assertTrue(send("ALERT|PC-007|AnyDesk running").startsWith("OK"));
        }
        assertEquals(-1, AuditLogObserver.verify(state.resolve("audit.log")), "audit chain intact");
    }

    @Test
    void tp7LegacyCheckinStillWorks() throws Exception {
        try (Listener hr = new Listener("ROLE|HR")) {
            assertEquals("RESULT|Attendance recorded: IN ON_TIME (3 min after 08:00)", send("CHECKIN|E0002|08:03"));
            assertTrue(hr.next().contains("via=TP7_CLIENT_TIME"));
            assertTrue(send("CHECKIN|E0002|09:00").startsWith("ERROR|R7"));
            assertEquals("ERROR|Invalid time format. Use HH:mm.", send("CHECKIN|E0005|8h30"));
            assertEquals("ERROR|Unknown request.", send("HELLO"));
            assertEquals("ERROR|Unknown role. Use ROLE|HR or ROLE|MANAGER|<deptId>", send("ROLE|BOSS"));
        }
    }
}
