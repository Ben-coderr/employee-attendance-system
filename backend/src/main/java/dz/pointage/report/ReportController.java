package dz.pointage.report;

import dz.pointage.attendance.AttendanceRecordView;
import dz.pointage.audit.AuditService;
import dz.pointage.common.ApiException;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.CurrentUser;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reports and analytics. HR and management see the whole company, a department manager only their
 * department (enforced in {@link ReportService#scope}). Other roles get 403.
 */
@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final ReportService reports;
    private final ReportExporter exporter;
    private final AuditService audit;
    private final Clock clock;

    public ReportController(ReportService reports, ReportExporter exporter, AuditService audit, Clock clock) {
        this.reports = reports;
        this.exporter = exporter;
        this.audit = audit;
        this.clock = clock;
    }

    private ReportService.Period period(LocalDate from, LocalDate to, String departmentId) {
        AppUserDetails u = CurrentUser.get();
        if (from != null && to != null && to.isBefore(from)) throw ApiException.badRequest("BAD_PERIOD", "'to' is before 'from'");
        return new ReportService.Period(from, to, reports.scope(u, departmentId));
    }

    @GetMapping("/range")
    public Map<String, Object> range() {
        reports.scope(CurrentUser.get(), null);
        return reports.dataRange();
    }

    /** Everything the analytics page needs in one call. */
    @GetMapping("/overview")
    public Map<String, Object> overview(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                        @RequestParam(required = false) String departmentId,
                                        @RequestParam(defaultValue = "3") int minLateDays) {
        var p = period(from, to, departmentId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("period", Map.of("from", String.valueOf(from), "to", String.valueOf(to),
                "departmentId", p.departmentId() == null ? "ALL" : p.departmentId()));
        m.put("summary", reports.summary(p));
        m.put("departments", reports.byDepartment(p));
        m.put("trend", reports.trend(p, "day"));
        m.put("monthly", reports.trend(p, "month"));
        m.put("weekdays", reports.byWeekday(p));
        m.put("repeatedLateness", reports.repeatedLateness(p, minLateDays));
        return m;
    }

    @GetMapping("/employees")
    public List<Map<String, Object>> employees(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                               @RequestParam(required = false) String departmentId) {
        return reports.byEmployee(period(from, to, departmentId));
    }

    @GetMapping("/employees/{employeeId}")
    public Map<String, Object> employee(@PathVariable String employeeId,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        AppUserDetails u = CurrentUser.get();
        if (!employeeId.equals(u.employeeId())) {
            String dept = reports.scope(u, null); // 403 for roles without report access
            if (dept != null && !dept.equals(reports.departmentOf(employeeId))) {
                throw ApiException.forbidden("OUT_OF_SCOPE", "This employee is not in your department");
            }
        }
        return reports.employee(employeeId, new ReportService.Period(from, to, null));
    }

    @GetMapping("/lateness")
    public List<Map<String, Object>> lateness(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                              @RequestParam(required = false) String departmentId,
                                              @RequestParam(defaultValue = "3") int minDays) {
        return reports.repeatedLateness(period(from, to, departmentId), minDays);
    }

    @GetMapping("/daily")
    public Map<String, Object> daily(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                     @RequestParam(required = false) String departmentId) {
        var p = period(date, date, departmentId);
        return Map.of("summary", reports.summary(p), "records", reports.day(date, p.departmentId()));
    }

    /** type = monthly | daily | lateness ; format = xlsx | pdf */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam String type, @RequestParam String format,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                         @RequestParam(required = false) String departmentId,
                                         @RequestParam(defaultValue = "3") int minDays) {
        AppUserDetails u = CurrentUser.get();
        if (!format.equals("xlsx") && !format.equals("pdf")) throw ApiException.badRequest("BAD_FORMAT", "Use xlsx or pdf");
        if ("daily".equals(type)) to = from;
        if (from == null || to == null) throw ApiException.badRequest("PERIOD_REQUIRED", "Choose the period");
        var p = period(from, to, departmentId);
        String scopeLabel = p.departmentId() == null ? "All departments" : "Department " + p.departmentId();
        List<String> subtitle = List.of(
                "Period: " + from + (from.equals(to) ? "" : " to " + to) + " · " + scopeLabel,
                "Generated by " + u.username() + " on " + LocalDateTime.now(clock).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
                "Rates use all records of the period. Worked hours count only days with both arrival and departure.",
                "The initial dataset is synthetic (classroom data) and must not be used for real HR decisions.");
        ReportExporter.Report report = switch (type) {
            case "monthly" -> monthly(p, subtitle, minDays);
            case "daily" -> daily(p, subtitle);
            case "lateness" -> new ReportExporter.Report("Repeated lateness report", subtitle, List.of(latenessTable(p, minDays)));
            default -> throw ApiException.badRequest("BAD_TYPE", "Use monthly, daily or lateness");
        };
        byte[] bytes = format.equals("xlsx") ? exporter.xlsx(report) : exporter.pdf(report);
        String file = "attendance_" + type + "_" + from + (from.equals(to) ? "" : "_" + to) + "_"
                + (p.departmentId() == null ? "all" : p.departmentId()) + "." + format;
        audit.log("REPORT_EXPORTED", "REPORT", type, file);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file).build().toString())
                .contentType(format.equals("xlsx")
                        ? MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                        : MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    private ReportExporter.Report monthly(ReportService.Period p, List<String> subtitle, int minDays) {
        Map<String, Object> s = reports.summary(p);
        List<Map<String, Object>> kpis = new ArrayList<>();
        kpis.add(kpi("Attendance records", s.get("records")));
        kpis.add(kpi("Employees", s.get("employees")));
        kpis.add(kpi("Attendance rate (%)", s.get("attendanceRate")));
        kpis.add(kpi("Absence rate (%)", s.get("absenceRate")));
        kpis.add(kpi("Late arrivals", s.get("late")));
        kpis.add(kpi("Late rate (%)", s.get("lateRate")));
        kpis.add(kpi("Average lateness (min, late days only)", s.get("avgLateMinutes")));
        kpis.add(kpi("Early departures", s.get("earlyLeaves")));
        kpis.add(kpi("Missing check-outs", s.get("missingCheckout")));
        kpis.add(kpi("Worked hours (complete days)", s.get("workedHours")));
        return new ReportExporter.Report("Monthly attendance report", subtitle, List.of(
                new ReportExporter.Table("Summary", List.of("Indicator", "Value"), List.of("indicator", "value"), kpis),
                new ReportExporter.Table("Departments",
                        List.of("Dept", "Department", "Employees", "Records", "Attendance %", "Late %", "Absence %",
                                "Avg late (min)", "Early leaves", "Missing check-outs"),
                        List.of("departmentId", "departmentName", "employees", "records", "attendanceRate", "lateRate",
                                "absenceRate", "avgLateMinutes", "earlyLeaves", "missingCheckout"),
                        reports.byDepartment(p)),
                new ReportExporter.Table("Employees",
                        List.of("ID", "Name", "Department", "Schedule", "Records", "Present", "Late days", "Late min",
                                "Absent", "Missing check-out", "Early leaves", "Worked h", "Attendance %"),
                        List.of("employeeId", "fullName", "departmentName", "scheduleId", "records", "present", "late",
                                "totalLateMinutes", "absent", "missingCheckout", "earlyLeaves", "workedHours", "attendanceRate"),
                        reports.byEmployee(p)),
                latenessTable(p, minDays),
                missingTable(p)));
    }

    private ReportExporter.Report daily(ReportService.Period p, List<String> subtitle) {
        List<Map<String, Object>> rows = reports.day(p.from(), p.departmentId()).stream().map(ReportController::recordRow).toList();
        return new ReportExporter.Report("Daily attendance report", subtitle, List.of(
                new ReportExporter.Table("Attendance", List.of("ID", "Name", "Department", "Scheduled", "Arrival", "Departure",
                        "Status", "Late min", "Early min", "Worked"),
                        List.of("employeeId", "fullName", "departmentName", "scheduled", "arrival", "departure", "status",
                                "lateMinutes", "earlyLeaveMinutes", "worked"), rows)));
    }

    private ReportExporter.Table latenessTable(ReportService.Period p, int minDays) {
        return new ReportExporter.Table("Repeated lateness (" + minDays + "+ days)",
                List.of("ID", "Name", "Department", "Late days", "Total late min", "Avg late", "Max late", "Last late day"),
                List.of("employeeId", "fullName", "departmentName", "lateDays", "totalLateMinutes", "avgLateMinutes",
                        "maxLateMinutes", "lastLateDate"),
                reports.repeatedLateness(p, minDays));
    }

    private ReportExporter.Table missingTable(ReportService.Period p) {
        return new ReportExporter.Table("Missing check-outs to fix",
                List.of("Date", "ID", "Name", "Department", "Arrival", "Late min"),
                List.of("workDate", "employeeId", "fullName", "departmentName", "arrival", "lateMinutes"),
                reports.missingCheckouts(p).stream().map(ReportController::recordRow).toList());
    }

    private static Map<String, Object> kpi(String name, Object value) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("indicator", name);
        m.put("value", value);
        return m;
    }

    private static Map<String, Object> recordRow(AttendanceRecordView r) {
        DateTimeFormatter hm = DateTimeFormatter.ofPattern("HH:mm");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("workDate", r.workDate().toString());
        m.put("employeeId", r.employeeId());
        m.put("fullName", r.fullName());
        m.put("departmentName", r.departmentName());
        m.put("scheduled", r.scheduledStart().format(hm) + "–" + r.scheduledEnd().format(hm));
        m.put("arrival", r.arrivalTime() == null ? null : r.arrivalTime().format(hm));
        m.put("departure", r.departureTime() == null ? null : r.departureTime().format(hm));
        m.put("status", r.status());
        m.put("lateMinutes", r.lateMinutes());
        m.put("earlyLeaveMinutes", r.earlyLeaveMinutes());
        m.put("worked", r.workedMinutes() == null ? null : r.workedMinutes() / 60 + "h" + String.format("%02d", r.workedMinutes() % 60));
        return m;
    }
}
