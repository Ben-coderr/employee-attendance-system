package dz.pointage.socket;

import dz.pointage.attendance.AttendanceQueryService;
import dz.pointage.attendance.AttendanceRecordView;
import dz.pointage.common.ApiException;
import dz.pointage.config.AppProperties;
import dz.pointage.observer.AttendanceEventPublisher;
import dz.pointage.organization.EmployeeDirectory;
import dz.pointage.organization.EmployeeDirectory.EmployeeInfo;
import dz.pointage.report.ReportService;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.AuthService;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * TP6/TP7: Java TCP socket server on port 5000, connected to the real business logic and the
 * central database (no hard-coded data).
 *
 * <pre>
 * Protocol: one UTF-8 text line per message, fields separated by '|'.
 *   HELP                       list of commands
 *   PING                       PONG|server time
 *   AUTH|username|password     sign in (same accounts, lockout and audit as the web application)
 *   LOOKUP|employee|yyyy-MM-dd attendance of an employee (ID "E0001" or label "Employee_001") on a date
 *   TODAY|employee             attendance today
 *   STATS|yyyy-MM-dd           company (or own department) figures for a date
 *   SUBSCRIBE                  receive NOTIFICATION|... lines in real time (Observer pattern)
 *   QUIT                       BYE, then the server closes the connection
 * Errors: ERROR|CODE|message
 * </pre>
 * Scope rules are those of the web application: employees can only look themselves up, a department
 * manager only their department; HR and management see everyone.
 */
@Component
public class AttendanceSocketServer implements SmartLifecycle {
    private static final Logger log = LoggerFactory.getLogger(AttendanceSocketServer.class);
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
    private static final int MAX_CLIENTS = 50;
    private static final int IDLE_TIMEOUT_MS = 10 * 60 * 1000;

    private final AppProperties props;
    private final AuthService auth;
    private final EmployeeDirectory directory;
    private final AttendanceQueryService attendance;
    private final ReportService reports;
    private final AttendanceEventPublisher subject;
    private final Clock clock;

    private ExecutorService pool;
    private ServerSocket server;
    private volatile boolean running;
    private final AtomicInteger clients = new AtomicInteger();

    public AttendanceSocketServer(AppProperties props, AuthService auth, EmployeeDirectory directory,
                                  AttendanceQueryService attendance, ReportService reports, AttendanceEventPublisher subject,
                                  Clock clock) {
        this.props = props;
        this.auth = auth;
        this.directory = directory;
        this.attendance = attendance;
        this.reports = reports;
        this.subject = subject;
        this.clock = clock;
    }

    @Override
    public void start() {
        if (!props.socket().enabled()) return;
        try {
            server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(InetAddress.getByName(props.socket().bindAddress()), props.socket().port()));
        } catch (IOException e) {
            log.error("TCP server could not start on port {}: {}", props.socket().port(), e.getMessage());
            return;
        }
        pool = Executors.newFixedThreadPool(MAX_CLIENTS + 1);
        running = true;
        pool.submit(this::acceptLoop);
        log.info("TCP attendance server listening on {}:{}", props.socket().bindAddress(), port());
    }

    /** The real port (useful when configured with 0 in tests). */
    public int port() {
        return server == null ? -1 : server.getLocalPort();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket s = server.accept();
                if (clients.incrementAndGet() > MAX_CLIENTS) {
                    try (PrintWriter w = writer(s)) { w.println("ERROR|BUSY|Too many connections, try again later"); }
                    s.close();
                    clients.decrementAndGet();
                    continue;
                }
                pool.submit(() -> handle(s));
            } catch (IOException e) {
                if (running) log.warn("Accept failed: {}", e.getMessage());
            }
        }
    }

    private static PrintWriter writer(Socket s) throws IOException {
        return new PrintWriter(new java.io.OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
    }

    private void handle(Socket socket) {
        String remote = socket.getRemoteSocketAddress().toString();
        SocketSubscriber subscriber = null;
        AppUserDetails user = null;
        try (socket; BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = writer(socket)) {
            socket.setSoTimeout(IDLE_TIMEOUT_MS);
            out.println("WELCOME|Employee Attendance Server|Type HELP for the list of commands");
            String line;
            while ((line = in.readLine()) != null) {
                line = line.strip();
                if (line.isEmpty()) continue;
                if (line.length() > 500) { out.println("ERROR|TOO_LONG|Line too long"); continue; }
                String[] p = line.split("\\|", -1);
                String cmd = p[0].toUpperCase();
                try {
                    switch (cmd) {
                        case "HELP" -> out.println("HELP|PING · AUTH|user|password · LOOKUP|employee|yyyy-MM-dd · TODAY|employee · "
                                + "STATS|yyyy-MM-dd · SUBSCRIBE · QUIT");
                        case "PING" -> out.println("PONG|" + java.time.LocalDateTime.now(clock).withNano(0));
                        case "AUTH" -> {
                            if (p.length < 3) { out.println("ERROR|BAD_REQUEST|Use AUTH|username|password"); break; }
                            user = auth.authenticate(p[1], p[2], socket.getInetAddress().getHostAddress(), "TCP");
                            out.println("OK|AUTHENTICATED|" + user.role() + "|" + user.fullName());
                        }
                        case "LOOKUP" -> {
                            requireAuth(user);
                            if (p.length < 3) { out.println("ERROR|BAD_REQUEST|Use LOOKUP|employee|yyyy-MM-dd"); break; }
                            out.println(lookup(user, p[1], LocalDate.parse(p[2].trim())));
                        }
                        case "TODAY" -> {
                            requireAuth(user);
                            if (p.length < 2) { out.println("ERROR|BAD_REQUEST|Use TODAY|employee"); break; }
                            out.println(lookup(user, p[1], LocalDate.now(clock)));
                        }
                        case "STATS" -> {
                            requireAuth(user);
                            LocalDate d = p.length > 1 && !p[1].isBlank() ? LocalDate.parse(p[1].trim()) : LocalDate.now(clock);
                            String dept = reports.scope(user, null);
                            Map<String, Object> s = reports.summary(new ReportService.Period(d, d, dept));
                            out.println("STATS|" + d + "|" + (dept == null ? "ALL" : dept) + "|records=" + s.get("records")
                                    + "|present=" + s.get("present") + "|late=" + s.get("late") + "|absent=" + s.get("absent")
                                    + "|missing_checkout=" + s.get("missingCheckout") + "|attendance_rate=" + s.get("attendanceRate") + "%");
                        }
                        case "SUBSCRIBE" -> {
                            requireAuth(user);
                            if (!user.isCompanyWide() && user.departmentScope() == null) {
                                out.println("ERROR|FORBIDDEN|Only HR, management and department managers can subscribe");
                                break;
                            }
                            if (subscriber == null) {
                                subscriber = new SocketSubscriber(user, out);
                                subject.attach(subscriber);
                                socket.setSoTimeout(0); // listeners stay connected
                            }
                            out.println("OK|SUBSCRIBED|" + (user.departmentScope() == null ? "all departments" : "department " + user.departmentScope()));
                        }
                        case "QUIT", "EXIT" -> {
                            out.println("BYE|Connection closed");
                            return;
                        }
                        default -> out.println("ERROR|UNKNOWN_COMMAND|" + cmd + " (type HELP)");
                    }
                } catch (ApiException e) {
                    out.println("ERROR|" + e.code() + "|" + e.getMessage());
                } catch (DateTimeParseException e) {
                    out.println("ERROR|BAD_DATE|Use the format yyyy-MM-dd");
                } catch (RuntimeException e) {
                    log.warn("TCP command failed: {}", e.getMessage());
                    out.println("ERROR|SERVER_ERROR|The request could not be processed");
                }
            }
        } catch (SocketTimeoutException e) {
            log.debug("Idle TCP client {} disconnected", remote);
        } catch (SocketException e) {
            log.debug("TCP client {} closed the connection", remote);
        } catch (IOException e) {
            log.warn("TCP client {}: {}", remote, e.getMessage());
        } finally {
            if (subscriber != null) subject.detach(subscriber);
            clients.decrementAndGet();
        }
    }

    private static void requireAuth(AppUserDetails user) {
        if (user == null) throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "Send AUTH|username|password first");
    }

    /** Same scope rules as the REST API. */
    String lookup(AppUserDetails user, String key, LocalDate date) {
        EmployeeInfo e = directory.findByIdOrName(key)
                .orElseThrow(() -> ApiException.notFound("Employee " + key.trim()));
        boolean allowed = user.isCompanyWide() || e.employeeId().equals(user.employeeId())
                || (user.departmentScope() != null && user.departmentScope().equals(e.departmentId()));
        if (!allowed) throw ApiException.forbidden("OUT_OF_SCOPE", "You cannot look up this employee");
        AttendanceRecordView r = attendance.search(new AttendanceQueryService.Filter(date, date, null, e.employeeId(), null, null,
                null, null), 0, 1).items().stream().findFirst().orElse(null);
        String who = e.employeeId() + "|" + e.fullName() + "|" + e.departmentName() + "|" + date;
        if (r == null) return "RESULT|" + who + "|NO_RECORD|No attendance record for this day";
        StringBuilder sb = new StringBuilder("RESULT|").append(who).append('|').append(r.status())
                .append("|scheduled=").append(r.scheduledStart().format(HM)).append('-').append(r.scheduledEnd().format(HM))
                .append("|arrival=").append(r.arrivalTime() == null ? "-" : r.arrivalTime().format(HM))
                .append("|departure=").append(r.departureTime() == null ? "-" : r.departureTime().format(HM))
                .append("|late_minutes=").append(r.lateMinutes() == null ? "-" : r.lateMinutes());
        if (r.arrivalTime() == null) sb.append("|Absent");
        else sb.append(r.late() ? "|Present, late by " + r.lateMinutes() + " min" : "|Present, on time");
        return sb.toString();
    }

    @Override
    public void stop() {
        running = false;
        try {
            if (server != null) server.close();
        } catch (IOException ignored) {
            // closing
        }
        if (pool != null) pool.shutdownNow();
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
