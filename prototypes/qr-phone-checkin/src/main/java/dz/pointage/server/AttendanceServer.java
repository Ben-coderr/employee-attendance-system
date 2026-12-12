package dz.pointage.server;

import dz.pointage.core.AttendanceService;
import dz.pointage.data.ExcelAttendanceRepository;
import dz.pointage.model.AttendanceEvent;
import dz.pointage.model.Category;
import dz.pointage.model.Employee;
import dz.pointage.model.EventType;
import dz.pointage.observer.AttendanceObserver;
import dz.pointage.observer.AttendanceSubject;
import dz.pointage.observer.AuditLogObserver;
import dz.pointage.observer.DepartmentManagerObserver;
import dz.pointage.observer.HRObserver;
import dz.pointage.security.CryptoUtil;
import dz.pointage.security.DeviceRegistry;
import dz.pointage.security.NonceService;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.PublicKey;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Central attendance server = the Subject of the Observer pattern (dossier Phase VI, TP7).
 * Plain TCP sockets on port 5000, one thread per connection, line-based text protocol:
 *
 * <pre>
 *  ROLE|HR                                      -> stays open, receives every NOTIFICATION   (TP7)
 *  ROLE|MANAGER|&lt;deptId&gt;                         -> stays open, receives own department only   (FR-08)
 *  CHECKIN|&lt;empId&gt;|&lt;HH:mm&gt;                      -> TP7 demo mode: time typed by the client
 *  NONCE|&lt;pcId&gt;                                 -> QR|&lt;payload&gt;|&lt;ttl&gt;  rotating QR token       (FR-01)
 *  SCAN|&lt;empId&gt;|&lt;IN|OUT|...&gt;|&lt;signature&gt;|&lt;qrPayload&gt;  -> RESULT|... or ERROR|...  (FR-04/05)
 *  ENROLL|&lt;hrId&gt;|&lt;empId&gt;|&lt;label&gt;|&lt;publicKey&gt;  -> OK|... or ERROR|403 ...                    (FR-06)
 *  REVOKE|&lt;hrId&gt;|&lt;empId&gt;|&lt;reason&gt;              -> OK|... or ERROR|403 ...                    (FR-06)
 *  ALERT|&lt;pcId&gt;|&lt;reason&gt;                       -> workstation reports a remote session       (FR-02)
 *  exit                                         -> closes the connection
 * </pre>
 * In production the same messages travel over TLS (HTTPS REST + WebSocket push); see dossier Annex A.
 */
public final class AttendanceServer implements AttendanceSubject {

    public static final ZoneId COMPANY_ZONE = ZoneId.of("Africa/Algiers");
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("H:mm");

    private final List<AttendanceObserver> observers = new CopyOnWriteArrayList<>();
    private final AttendanceService attendance;
    private final NonceService nonces;
    private final DeviceRegistry devices;
    private final Clock clock;
    private final int ttlSeconds;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private volatile ServerSocket serverSocket;

    public AttendanceServer(ExcelAttendanceRepository repo, Path stateDir, int graceMinutes, int ttlSeconds,
                            Clock clock) {
        this.clock = clock;
        this.ttlSeconds = ttlSeconds;
        this.attendance = new AttendanceService(repo, graceMinutes, stateDir.resolve("attendance_events.csv"));
        this.nonces = new NonceService(clock, ttlSeconds);
        this.devices = new DeviceRegistry(stateDir.resolve("trusted_devices.properties"), repo::findEmployee);
        registerObserver(new AuditLogObserver(stateDir.resolve("audit.log")));   // always-on observer
    }

    // ------------------------------------------------------------------ Subject

    @Override
    public void registerObserver(AttendanceObserver observer) {
        observers.add(observer);
        log("Observer registered: " + observer.getClass().getSimpleName() + " (" + observers.size() + " total)");
    }

    @Override
    public void removeObserver(AttendanceObserver observer) {
        if (observers.remove(observer)) {
            log("Observer removed: " + observer.getClass().getSimpleName());
        }
    }

    @Override
    public void notifyObservers(AttendanceEvent event) {
        for (AttendanceObserver o : observers) {
            o.update(event);
            if (!o.isConnected()) {
                removeObserver(o);
            }
        }
    }

    // ------------------------------------------------------------------ network

    /** Starts listening (port 0 = any free port, used by tests). Returns the real port. */
    public int start(int port) throws IOException {
        serverSocket = new ServerSocket(port);
        pool.submit(() -> {
            while (!serverSocket.isClosed()) {
                try {
                    Socket s = serverSocket.accept();
                    pool.submit(() -> handleClient(s));
                } catch (SocketException closed) {
                    return;
                } catch (IOException e) {
                    log("Accept error: " + e.getMessage());
                }
            }
        });
        return serverSocket.getLocalPort();
    }

    public void stop() throws IOException {
        if (serverSocket != null) {
            serverSocket.close();
        }
        pool.shutdownNow();
    }

    private void handleClient(Socket socket) {
        AttendanceObserver registered = null;
        try (Socket client = socket;
             BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(client.getOutputStream(), true, StandardCharsets.UTF_8)) {
            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (line.equalsIgnoreCase("exit")) {
                    break;
                }
                if (line.startsWith("ROLE|")) {
                    registered = subscribe(line, out);
                    if (registered != null) {
                        while (in.readLine() != null) {
                            // keep the observer connection open until the client leaves
                        }
                        break;
                    }
                    continue;
                }
                out.println(handle(line, client.getInetAddress().getHostAddress()));
            }
        } catch (IOException e) {
            log("Client error: " + e.getMessage());
        } finally {
            if (registered != null) {
                removeObserver(registered);
            }
        }
    }

    private AttendanceObserver subscribe(String line, PrintWriter out) {
        String[] p = line.split("\\|");
        if (p.length >= 2 && p[1].equalsIgnoreCase("HR")) {
            HRObserver o = new HRObserver(out);
            out.println("REGISTERED|HR connected successfully.");
            registerObserver(o);
            return o;
        }
        if (p.length >= 3 && p[1].equalsIgnoreCase("MANAGER")) {
            DepartmentManagerObserver o = new DepartmentManagerObserver(out, p[2].trim());
            out.println("REGISTERED|Manager of department " + p[2].trim() + " connected.");
            registerObserver(o);
            return o;
        }
        out.println("ERROR|Unknown role. Use ROLE|HR or ROLE|MANAGER|<deptId>");
        return null;
    }

    /** Handles one request line and returns the one-line response. Package-private for tests. */
    String handle(String line, String remoteIp) {
        String command = line.split("\\|", 2)[0].toUpperCase(Locale.ROOT);
        try {
            switch (command) {
                case "CHECKIN":
                    return checkinTp7(line);
                case "NONCE":
                    return nonce(line);
                case "SCAN":
                    return scan(line, remoteIp);
                case "ENROLL":
                    return enroll(line);
                case "REVOKE":
                    return revoke(line);
                case "ALERT":
                    return alert(line);
                default:
                    return "ERROR|Unknown request.";
            }
        } catch (DeviceRegistry.ForbiddenException e) {
            return "ERROR|" + e.getMessage();
        } catch (RuntimeException | java.security.GeneralSecurityException e) {
            return "ERROR|" + e.getMessage();
        }
    }

    /** TP7 compatibility: CHECKIN|E0001|08:44 (the client types the time - demo only, see FR-05). */
    private String checkinTp7(String line) {
        String[] p = line.split("\\|", 3);
        if (p.length != 3 || p[1].isBlank()) {
            return "ERROR|Invalid attendance request. Use CHECKIN|<employeeId>|<HH:mm>";
        }
        LocalTime t;
        try {
            t = LocalTime.parse(p[2].trim(), HHMM);
        } catch (RuntimeException e) {
            return "ERROR|Invalid time format. Use HH:mm.";
        }
        LocalDateTime when = LocalDateTime.now(clock.withZone(COMPANY_ZONE)).with(t);
        return result(attendance.record(p[1].trim(), EventType.IN, when, "TP7_CLIENT_TIME", null));
    }

    private String nonce(String line) {
        String[] p = line.split("\\|");
        if (p.length != 2 || p[1].isBlank()) {
            return "ERROR|Use NONCE|<pcId>";
        }
        return "QR|" + nonces.issue(p[1].trim()).payload() + "|" + ttlSeconds;
    }

    /** FR-04: SCAN|empId|eventType|signatureB64|PTG1|pcId|nonce|expires */
    private String scan(String line, String remoteIp) {
        String[] p = line.split("\\|", 5);
        if (p.length != 5) {
            return "ERROR|Use SCAN|<empId>|<eventType>|<signature>|<qrPayload>";
        }
        String empId = p[1].trim().toUpperCase(Locale.ROOT);
        EventType type = EventType.valueOf(p[2].trim().toUpperCase(Locale.ROOT));
        NonceService.QrToken qr = NonceService.QrToken.parse(p[4]);

        Optional<PublicKey> key = devices.activeKey(empId);
        if (key.isEmpty()) {
            return securityAlert(empId, qr.pcId(), "UNREGISTERED_DEVICE", "scan from a phone that is not enrolled");
        }
        String message = CryptoUtil.scanMessage(qr.pcId(), qr.nonce(), empId, type.name());
        if (!CryptoUtil.verify(key.get(), message, p[3].trim())) {
            return securityAlert(empId, qr.pcId(), "BAD_SIGNATURE", "signature does not match the enrolled phone");
        }
        NonceService.Result r = nonces.consume(qr.pcId(), qr.nonce());
        if (r != NonceService.Result.OK) {
            return securityAlert(empId, qr.pcId(), "QR_" + r, "QR token rejected (" + r + ") from " + remoteIp);
        }
        LocalDateTime now = LocalDateTime.now(clock.withZone(COMPANY_ZONE));   // server clock is the authority
        return result(attendance.record(empId, type, now, "QR_SCAN", qr.pcId()));
    }

    private String enroll(String line) throws java.security.GeneralSecurityException {
        String[] p = line.split("\\|", 5);
        if (p.length != 5) {
            return "ERROR|Use ENROLL|<hrId>|<empId>|<label>|<publicKey>";
        }
        DeviceRegistry.Device d = devices.enroll(p[1].trim().toUpperCase(Locale.ROOT),
                p[2].trim().toUpperCase(Locale.ROOT), p[3].trim(), p[4].trim());
        adminEvent(d.employeeId(), "DEVICE_ADD", "device " + d.deviceId() + " '" + d.label() + "' enrolled by "
                + d.enrolledBy());
        return "OK|Device " + d.deviceId() + " enrolled for " + d.employeeId();
    }

    private String revoke(String line) {
        String[] p = line.split("\\|", 4);
        if (p.length < 3) {
            return "ERROR|Use REVOKE|<hrId>|<empId>|<reason>";
        }
        DeviceRegistry.Device d = devices.revoke(p[1].trim().toUpperCase(Locale.ROOT), p[2].trim().toUpperCase(Locale.ROOT));
        adminEvent(d.employeeId(), "DEVICE_REVOKE", "device " + d.deviceId() + " revoked by "
                + p[1].trim().toUpperCase(Locale.ROOT) + (p.length == 4 ? ": " + p[3].trim() : ""));
        return "OK|Device revoked for " + d.employeeId();
    }

    private String alert(String line) {
        String[] p = line.split("\\|", 3);
        if (p.length != 3) {
            return "ERROR|Use ALERT|<pcId>|<reason>";
        }
        notifyObservers(new AttendanceEvent(Category.ALERT, null, null, null, null, null,
                LocalDateTime.now(clock.withZone(COMPANY_ZONE)), "REMOTE_SESSION_BLOCKED", 0, p[1].trim(),
                "WORKSTATION", p[2].trim()));
        return "OK|Alert recorded";
    }

    // ------------------------------------------------------------------ helpers

    private String result(AttendanceService.Decision d) {
        if (!d.accepted()) {
            return "ERROR|" + d.message();
        }
        notifyObservers(d.event());
        log(d.event().employeeId() + " " + d.event().eventType() + " " + d.event().status());
        return "RESULT|" + d.message();
    }

    private String securityAlert(String empId, String pcId, String status, String detail) {
        Optional<Employee> e = attendance.employee(empId);
        notifyObservers(new AttendanceEvent(Category.ALERT, empId, e.map(Employee::label).orElse(null),
                e.map(Employee::departmentId).orElse(null), e.map(Employee::departmentName).orElse(null), null,
                LocalDateTime.now(clock.withZone(COMPANY_ZONE)), status, 0, pcId, "QR_SCAN", detail));
        log("ALERT " + status + " " + empId + " " + detail);
        return "ERROR|" + status + ": " + detail;
    }

    private void adminEvent(String empId, String status, String detail) {
        Optional<Employee> e = attendance.employee(empId);
        notifyObservers(new AttendanceEvent(Category.ADMIN, empId, e.map(Employee::label).orElse(null),
                e.map(Employee::departmentId).orElse(null), e.map(Employee::departmentName).orElse(null), null,
                LocalDateTime.now(clock.withZone(COMPANY_ZONE)), status, 0, null, "HR_PORTAL", detail));
    }

    private static void log(String msg) {
        System.out.println("[server] " + msg);
    }

    // ------------------------------------------------------------------ main

    /**
     * Arguments (all optional): --port 5000 --data data/Attendance_Dataset.xlsx --state data/runtime
     * --grace 5 --ttl 15
     */
    public static void main(String[] args) throws Exception {
        Args a = new Args(args);
        int port = a.integer("--port", 5000);
        Path data = Path.of(a.text("--data", "data/Attendance_Dataset.xlsx"));
        Path state = Path.of(a.text("--state", "data/runtime"));
        int grace = a.integer("--grace", 5);
        int ttl = a.integer("--ttl", 15);

        ExcelAttendanceRepository repo = new ExcelAttendanceRepository(data);
        AttendanceServer server = new AttendanceServer(repo, state, grace, ttl, Clock.systemUTC());
        int real = server.start(port);
        System.out.println("Attendance Server Started on port " + real + " - " + repo.employees().size()
                + " employees loaded, grace " + grace + " min, QR TTL " + ttl + " s.");
        System.out.println("Waiting for clients... (Ctrl+C to stop)");
        Thread.currentThread().join();
    }

    /** Tiny "--key value" argument parser shared by all mains. */
    public static final class Args {
        private final String[] args;

        public Args(String[] args) {
            this.args = args;
        }

        public String text(String key, String def) {
            for (int i = 0; i < args.length - 1; i++) {
                if (args[i].equals(key)) {
                    return args[i + 1];
                }
            }
            return def;
        }

        public int integer(String key, int def) {
            return Integer.parseInt(text(key, String.valueOf(def)));
        }

        public boolean flag(String key) {
            return java.util.Arrays.asList(args).contains(key);
        }
    }
}
