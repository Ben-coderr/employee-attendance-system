package dz.pointage.tp6;

import dz.pointage.data.ExcelAttendanceRepository;
import dz.pointage.model.DailyRecord;
import dz.pointage.model.Employee;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/**
 * TP6 Part 2 - Student B (server administrator) owns the Excel workbook.
 * Student A sends "employeeName|yyyy-MM-dd" (name = Employee_001 or id = E0001); the server searches the
 * workbook and answers whether the employee was present and whether he/she was late.
 * Several Student A clients can query at the same time (one thread per client).
 * Run: AttendanceLookupServer [port] [path/to/Attendance_Dataset.xlsx]
 */
public class AttendanceLookupServer {

    private final ExcelAttendanceRepository repo;

    public AttendanceLookupServer(ExcelAttendanceRepository repo) {
        this.repo = repo;
    }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 5000;
        Path file = Path.of(args.length > 1 ? args[1] : "data/Attendance_Dataset.xlsx");
        System.out.println("Loading " + file.toAbsolutePath() + " ...");
        AttendanceLookupServer server = new AttendanceLookupServer(new ExcelAttendanceRepository(file));
        try (ServerSocket ss = new ServerSocket(port)) {
            System.out.println("Attendance lookup server started on port " + port + ". Waiting for Student A...");
            while (true) {
                Socket s = ss.accept();
                new Thread(() -> server.serve(s)).start();
            }
        }
    }

    void serve(Socket socket) {
        String who = socket.getInetAddress().getHostAddress();
        System.out.println("Client connected: " + who);
        try (Socket s = socket;
             BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(s.getOutputStream(), true, StandardCharsets.UTF_8)) {
            String line;
            while ((line = in.readLine()) != null && !line.trim().equalsIgnoreCase("exit")) {
                String answer = answer(line);
                System.out.println(who + " asked [" + line + "] -> " + answer);
                out.println(answer);
            }
        } catch (Exception e) {
            System.out.println("Client error: " + e.getMessage());
        }
        System.out.println("Client disconnected: " + who);
    }

    /** Builds the response for one "name|date" request. */
    public String answer(String request) {
        String[] p = request.split("[|;,]");
        if (p.length != 2) {
            return "ERROR|Send: <employee name or id>|<yyyy-MM-dd>";
        }
        Optional<Employee> emp = repo.findEmployee(p[0].trim());
        if (emp.isEmpty()) {
            return "NOT_FOUND|No employee named '" + p[0].trim() + "'";
        }
        LocalDate day;
        try {
            day = LocalDate.parse(p[1].trim());
        } catch (DateTimeParseException e) {
            return "ERROR|Invalid date '" + p[1].trim() + "', use yyyy-MM-dd";
        }
        Employee e = emp.get();
        String who = e.label() + " (" + e.id() + ", " + e.departmentName() + ")";
        Optional<DailyRecord> rec = repo.record(e.id(), day);
        if (rec.isEmpty()) {
            return "NO_RECORD|" + who + " has no attendance record on " + day
                    + (day.getDayOfWeek().getValue() >= 6 ? " (weekend)" : " (outside 2026-10-05..2026-11-03)");
        }
        DailyRecord r = rec.get();
        if (r.arrival() == null) {
            return "RESULT|" + who + " on " + day + ": ABSENT";
        }
        StringBuilder sb = new StringBuilder("RESULT|").append(who).append(" on ").append(day).append(": PRESENT, ");
        sb.append(r.lateMinutes() > 0 ? "LATE by " + r.lateMinutes() + " min" : "ON TIME");
        sb.append(" (arrival ").append(r.arrival().toLocalTime()).append(", scheduled ").append(r.scheduledStart());
        sb.append(r.departure() == null ? ", NO DEPARTURE RECORDED" : ", departure " + r.departure().toLocalTime());
        return sb.append(")").toString();
    }
}
