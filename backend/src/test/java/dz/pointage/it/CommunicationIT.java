package dz.pointage.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.pointage.observer.AttendanceEvent;
import dz.pointage.observer.AttendanceEventPublisher;
import dz.pointage.observer.AttendanceEventType;
import dz.pointage.observer.AttendanceObserver;
import dz.pointage.socket.AttendanceSocketServer;
import dz.pointage.support.IntegrationTest;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** TP6/TP7: TCP socket server and the Observer pattern. */
class CommunicationIT extends IntegrationTest {
    @Autowired AttendanceSocketServer server;
    @Autowired AttendanceEventPublisher publisher;
    @Autowired TransactionTemplate tx;

    /** A minimal TCP client. */
    private final class Client implements AutoCloseable {
        final Socket socket;
        final BufferedReader in;
        final PrintWriter out;

        Client() throws Exception {
            socket = new Socket("127.0.0.1", server.port());
            socket.setSoTimeout(5000);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
        }

        String send(String line) throws Exception {
            out.println(line);
            return in.readLine();
        }

        @Override
        public void close() throws Exception {
            socket.close();
        }
    }

    @Test
    @DisplayName("TCP-01 connection, greeting, PING and HELP")
    void connect() throws Exception {
        try (Client c = new Client()) {
            assertThat(c.in.readLine()).startsWith("WELCOME|");
            assertThat(c.send("PING")).startsWith("PONG|");
            assertThat(c.send("HELP")).isNotBlank();
        }
    }

    @Test
    @DisplayName("TCP-02 authentication is required and uses the application accounts")
    void auth() throws Exception {
        try (Client c = new Client()) {
            c.in.readLine();
            assertThat(c.send("LOOKUP|E0001|2026-10-14")).startsWith("ERROR|AUTH_REQUIRED");
            assertThat(c.send("AUTH|e0001|WrongPass2026")).startsWith("ERROR|");
            assertThat(c.send("AUTH|management|" + PASSWORD)).startsWith("OK|AUTHENTICATED|MANAGEMENT");
        }
    }

    @Test
    @DisplayName("TCP-03 several requests on one connection return data from the database")
    void multipleMessages() throws Exception {
        try (Client c = new Client()) {
            c.in.readLine();
            c.send("AUTH|management|" + PASSWORD);
            String r1 = c.send("LOOKUP|E0002|2026-10-14");
            String r2 = c.send("LOOKUP|Employee_002|2026-10-15");
            String s = c.send("STATS|2026-10-14");
            String unknown = c.send("LOOKUP|E9999|2026-10-14");
            String bad = c.send("NONSENSE");
            String db = jdbc.queryForObject("SELECT status FROM attendance_records WHERE employee_id = 'E0002' AND work_date = '2026-10-14'",
                    String.class);
            assertThat(r1).startsWith("RESULT|E0002|").contains("|2026-10-14|" + db + "|");
            assertThat(r2).startsWith("RESULT|E0002|").contains("|2026-10-15|");
            assertThat(s).startsWith("STATS|2026-10-14|");
            assertThat(unknown).startsWith("ERROR|NOT_FOUND");
            assertThat(bad).startsWith("ERROR|");
        }
    }

    @Test
    @DisplayName("TCP-04 scope rules: an employee can only look up themselves")
    void scope() throws Exception {
        try (Client c = new Client()) {
            c.in.readLine();
            c.send("AUTH|e0002|" + PASSWORD);
            assertThat(c.send("LOOKUP|E0002|2026-10-14")).startsWith("RESULT|E0002|");
            assertThat(c.send("LOOKUP|E0001|2026-10-14")).startsWith("ERROR|OUT_OF_SCOPE");
            assertThat(c.send("SUBSCRIBE")).startsWith("ERROR|");
        }
    }

    @Test
    @DisplayName("TCP-05 QUIT and disconnection: the server closes cleanly and keeps serving others")
    void disconnect() throws Exception {
        Client a = new Client();
        a.in.readLine();
        assertThat(a.send("QUIT")).startsWith("BYE");
        assertThat(a.in.readLine()).isNull();
        a.close();
        Client b = new Client();
        b.in.readLine();
        b.socket.close();                                // abrupt disconnection
        try (Client c = new Client()) {
            assertThat(c.in.readLine()).startsWith("WELCOME|");
            assertThat(c.send("PING")).startsWith("PONG|");
        }
    }

    @Test
    @DisplayName("TCP-06 / OBS-01 an HR client subscribed over TCP receives a real check-in in real time")
    void realTimeNotification() throws Exception {
        String emp = employeeOn("DAY-0800", 12);
        Browser b = employeeAtWorkstation(emp);
        try (Client hr = new Client()) {
            hr.in.readLine();
            assertThat(hr.send("AUTH|" + accountWithRole("HR_MANAGER", 0) + "|" + PASSWORD)).startsWith("OK|");
            assertThat(hr.send("SUBSCRIBE")).startsWith("OK|SUBSCRIBED");
            at(LocalDate.of(2026, 12, 11).atTime(8, 20));
            assertThat(b.post("/api/attendance/check-in", null).status()).isEqualTo(200);
            String line;
            boolean checkIn = false, late = false;
            while ((!checkIn || !late) && (line = hr.in.readLine()) != null) {
                if (line.contains(emp) && line.startsWith("NOTIFICATION|CHECK_IN|")) checkIn = true;
                if (line.contains(emp) && line.startsWith("NOTIFICATION|LATE_ARRIVAL|")) late = true;
            }
            assertThat(checkIn).isTrue();
            assertThat(late).isTrue();
        }
    }

    @Test
    @DisplayName("OBS-02 the Subject notifies every attached observer once, only after the transaction commits")
    void observerAfterCommit() {
        assertThat(publisher.observers()).extracting(AttendanceObserver::observerName)
                .contains("HRObserver", "DepartmentManagerObserver", "EmployeeObserver", "CompanyAdministratorObserver", "LiveFeedObserver");
        List<AttendanceEvent> received = new CopyOnWriteArrayList<>();
        AttendanceObserver probe = received::add;
        publisher.attach(probe);
        try {
            AttendanceEvent rolledBack = AttendanceEvent.of(AttendanceEventType.DAY_CLOSED, LocalDateTime.now()).message("rolled back").build();
            assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
                publisher.publish(rolledBack);
                throw new IllegalStateException("simulated failure");
            })).isInstanceOf(IllegalStateException.class);
            assertThat(received).isEmpty();

            AttendanceEvent committed = AttendanceEvent.of(AttendanceEventType.DAY_CLOSED, LocalDateTime.now()).message("committed").build();
            tx.executeWithoutResult(s -> {
                publisher.publish(committed);
                assertThat(received).isEmpty();          // not before the commit
            });
            assertThat(received).containsExactly(committed);
        } finally {
            publisher.detach(probe);
        }
        int size = publisher.observers().size();
        publisher.publish(AttendanceEvent.of(AttendanceEventType.DAY_CLOSED, LocalDateTime.now()).message("after detach").build());
        assertThat(received).hasSize(1);
        assertThat(publisher.observers()).hasSize(size);
    }
}
