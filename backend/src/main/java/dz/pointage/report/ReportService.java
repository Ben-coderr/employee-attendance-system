package dz.pointage.report;

import dz.pointage.attendance.AttendanceQueryService;
import dz.pointage.attendance.AttendanceRecordView;
import dz.pointage.common.ApiException;
import dz.pointage.security.AppUserDetails;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Attendance statistics computed from the database (never hard-coded).
 *
 * <p>Definitions (also in the user manual): every rate uses all records of the period as the
 * denominator. Attendance rate = days with an arrival / records. Late rate = days with late_minutes &gt; 0
 * / records. Absence rate = ABSENT / records. Worked hours only count days with both an arrival and a
 * departure; days with a missing check-out are listed separately and never paid as 0 h.
 */
@Service
public class ReportService {
    private final JdbcTemplate jdbc;
    private final AttendanceQueryService attendance;

    public ReportService(JdbcTemplate jdbc, AttendanceQueryService attendance) {
        this.jdbc = jdbc;
        this.attendance = attendance;
    }

    public record Period(LocalDate from, LocalDate to, String departmentId) {}

    private static final String STATS = """
            COUNT(*) AS records,
            COUNT(DISTINCT r.employee_id) AS employees,
            COALESCE(SUM(r.arrival_time IS NOT NULL), 0) AS present,
            COALESCE(SUM(COALESCE(r.late_minutes, 0) > 0), 0) AS late,
            COALESCE(SUM(r.status = 'ABSENT'), 0) AS absent,
            COALESCE(SUM(r.status = 'MISSING_CHECKOUT'), 0) AS missing_checkout,
            COALESCE(SUM(COALESCE(r.early_leave_minutes, 0) > 0), 0) AS early_leaves,
            COALESCE(SUM(COALESCE(r.late_minutes, 0)), 0) AS total_late_minutes,
            AVG(CASE WHEN r.late_minutes > 0 THEN r.late_minutes END) AS avg_late_minutes,
            MAX(r.late_minutes) AS max_late_minutes,
            COALESCE(SUM(r.worked_minutes), 0) AS worked_minutes,
            COALESCE(SUM(r.is_corrected), 0) AS corrected
            """;

    private static final String FROM = """
             FROM attendance_records r
             JOIN employees e ON e.employee_id = r.employee_id
             JOIN departments d ON d.department_id = e.department_id
            """;

    /** Department scope of the caller (a department manager is forced to their department). */
    public String scope(AppUserDetails u, String requested) {
        if (u.isCompanyWide()) return requested == null || requested.isBlank() ? null : requested;
        if (u.departmentScope() != null) {
            if (requested != null && !requested.isBlank() && !requested.equals(u.departmentScope())) {
                throw ApiException.forbidden("OUT_OF_SCOPE", "You can only report on your own department");
            }
            return u.departmentScope();
        }
        throw ApiException.forbidden("FORBIDDEN", "You do not have access to reports");
    }

    private String where(Period p, List<Object> args) {
        StringBuilder w = new StringBuilder(" WHERE 1=1");
        if (p.from() != null) { w.append(" AND r.work_date >= ?"); args.add(p.from()); }
        if (p.to() != null) { w.append(" AND r.work_date <= ?"); args.add(p.to()); }
        if (p.departmentId() != null) { w.append(" AND e.department_id = ?"); args.add(p.departmentId()); }
        return w.toString();
    }

    public Map<String, Object> summary(Period p) {
        List<Object> args = new ArrayList<>();
        Map<String, Object> m = jdbc.queryForMap("SELECT " + STATS + FROM + where(p, args), args.toArray());
        return withRates(m);
    }

    static Map<String, Object> withRates(Map<String, Object> raw) {
        Map<String, Object> m = new LinkedHashMap<>();
        raw.forEach((k, v) -> m.put(camel(k), v instanceof java.math.BigDecimal b
                ? (b.stripTrailingZeros().scale() <= 0 ? (Object) b.longValue() : (Object) b.doubleValue()) : v));
        long records = num(m.get("records"));
        long present = num(m.get("present"));
        m.put("attendanceRate", rate(present, records));
        m.put("lateRate", rate(num(m.get("late")), records));
        m.put("absenceRate", rate(num(m.get("absent")), records));
        m.put("missingCheckoutRate", rate(num(m.get("missingCheckout")), records));
        m.put("punctualityRate", rate(present - num(m.get("late")), present));
        Object avg = m.get("avgLateMinutes");
        if (avg instanceof Number n) m.put("avgLateMinutes", Math.round(n.doubleValue() * 10) / 10.0);
        m.put("workedHours", Math.round(num(m.get("workedMinutes")) / 6.0) / 10.0);
        return m;
    }

    public List<Map<String, Object>> byDepartment(Period p) {
        List<Object> args = new ArrayList<>();
        return jdbc.queryForList("SELECT e.department_id AS department_id, d.name AS department_name, " + STATS + FROM
                        + where(p, args) + " GROUP BY e.department_id, d.name ORDER BY e.department_id", args.toArray())
                .stream().map(ReportService::withRates).toList();
    }

    /** One row per employee: the monthly attendance report (also exported to Excel/PDF). */
    public List<Map<String, Object>> byEmployee(Period p) {
        List<Object> args = new ArrayList<>();
        return jdbc.queryForList("SELECT r.employee_id AS employee_id, e.full_name AS full_name, d.name AS department_name, "
                        + "e.schedule_id AS schedule_id, " + STATS + FROM + where(p, args)
                        + " GROUP BY r.employee_id, e.full_name, d.name, e.schedule_id ORDER BY r.employee_id", args.toArray())
                .stream().map(ReportService::withRates).toList();
    }

    /** Employees late on at least minDays days in the period (repeated lateness). */
    public List<Map<String, Object>> repeatedLateness(Period p, int minDays) {
        List<Object> args = new ArrayList<>();
        String w = where(p, args);
        args.add(minDays);
        return jdbc.queryForList("""
                SELECT r.employee_id AS employeeId, e.full_name AS fullName, d.name AS departmentName,
                       e.schedule_id AS scheduleId, COUNT(*) AS records,
                       SUM(COALESCE(r.late_minutes, 0) > 0) AS lateDays,
                       SUM(COALESCE(r.late_minutes, 0)) AS totalLateMinutes,
                       ROUND(AVG(CASE WHEN r.late_minutes > 0 THEN r.late_minutes END), 1) AS avgLateMinutes,
                       MAX(r.late_minutes) AS maxLateMinutes,
                       MAX(CASE WHEN r.late_minutes > 0 THEN r.work_date END) AS lastLateDate
                """ + FROM + w + "\n" + """
                 GROUP BY r.employee_id, e.full_name, d.name, e.schedule_id
                 HAVING lateDays >= ?
                 ORDER BY lateDays DESC, totalLateMinutes DESC""", args.toArray());
    }

    /** Monthly (or daily) trend of the main rates. */
    public List<Map<String, Object>> trend(Period p, String granularity) {
        List<Object> args = new ArrayList<>();
        String bucket = "day".equals(granularity) ? "DATE_FORMAT(r.work_date, '%Y-%m-%d')" : "DATE_FORMAT(r.work_date, '%Y-%m')";
        return jdbc.queryForList("SELECT " + bucket + " AS period, " + STATS + FROM + where(p, args)
                        + " GROUP BY period ORDER BY period", args.toArray())
                .stream().map(ReportService::withRates).toList();
    }

    public List<Map<String, Object>> byWeekday(Period p) {
        List<Object> args = new ArrayList<>();
        return jdbc.queryForList("SELECT WEEKDAY(r.work_date) AS weekday_index, DAYNAME(r.work_date) AS weekday, " + STATS + FROM
                        + where(p, args) + " GROUP BY weekday_index, weekday ORDER BY weekday_index", args.toArray())
                .stream().map(ReportService::withRates).toList();
    }

    public List<AttendanceRecordView> missingCheckouts(Period p) {
        return attendance.search(new AttendanceQueryService.Filter(p.from(), p.to(), p.departmentId(), null, "MISSING_CHECKOUT",
                null, "workDate", "asc"), 0, 5000).items();
    }

    public List<AttendanceRecordView> day(LocalDate date, String departmentId) {
        return attendance.search(new AttendanceQueryService.Filter(date, date, departmentId, null, null, null, "employee", "asc"),
                0, 5000).items();
    }

    /** Statistics of one employee (individual report). */
    public Map<String, Object> employee(String employeeId, Period p) {
        List<Object> args = new ArrayList<>();
        String w = where(new Period(p.from(), p.to(), null), args) + " AND r.employee_id = ?";
        args.add(employeeId);
        Map<String, Object> m = withRates(jdbc.queryForMap("SELECT " + STATS + FROM + w, args.toArray()));
        List<Object> args2 = new ArrayList<>();
        String w2 = where(new Period(p.from(), p.to(), null), args2) + " AND r.employee_id = ?";
        args2.add(employeeId);
        m.put("trend", jdbc.queryForList("SELECT DATE_FORMAT(r.work_date, '%Y-%m') AS period, " + STATS + FROM + w2
                + " GROUP BY period ORDER BY period", args2.toArray()).stream().map(ReportService::withRates).toList());
        return m;
    }

    public String departmentOf(String employeeId) {
        return jdbc.query("SELECT department_id FROM employees WHERE employee_id = ?", rs -> rs.next() ? rs.getString(1) : null,
                employeeId);
    }

    /** Range of dates that have data, to help users pick a period. */
    public Map<String, Object> dataRange() {
        return jdbc.queryForMap("SELECT MIN(work_date) AS firstDate, MAX(work_date) AS lastDate, COUNT(*) AS records FROM attendance_records");
    }

    private static String camel(String s) {
        StringBuilder b = new StringBuilder();
        boolean up = false;
        for (char c : s.toCharArray()) {
            if (c == '_') { up = true; continue; }
            b.append(up ? Character.toUpperCase(c) : c);
            up = false;
        }
        return b.toString();
    }

    static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0;
    }

    static Double rate(long part, long whole) {
        return whole == 0 ? null : Math.round(1000.0 * part / whole) / 10.0;
    }
}
