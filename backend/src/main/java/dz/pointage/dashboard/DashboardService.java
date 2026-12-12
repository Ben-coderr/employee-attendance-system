package dz.pointage.dashboard;

import dz.pointage.attendance.AttendanceCalculator;
import dz.pointage.attendance.AttendanceCalculator.Shift;
import dz.pointage.attendance.AttendanceQueryService;
import dz.pointage.attendance.AttendanceRecordView;
import dz.pointage.attendance.WorkstationService;
import dz.pointage.leave.LeaveCalendar;
import dz.pointage.organization.EmployeeDirectory;
import dz.pointage.organization.EmployeeDirectory.EmployeeInfo;
import dz.pointage.report.ReportService;
import dz.pointage.settings.SettingsService;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Figures of the dashboards, all computed from the database at request time. */
@Service
public class DashboardService {
    private final JdbcTemplate jdbc;
    private final EmployeeDirectory directory;
    private final AttendanceQueryService attendance;
    private final ReportService reports;
    private final SettingsService settings;
    private final WorkstationService workstations;
    private final LeaveCalendar leave;
    private final Clock clock;

    public DashboardService(JdbcTemplate jdbc, EmployeeDirectory directory, AttendanceQueryService attendance,
                            ReportService reports, SettingsService settings, WorkstationService workstations,
                            LeaveCalendar leave, Clock clock) {
        this.leave = leave;
        this.jdbc = jdbc;
        this.directory = directory;
        this.attendance = attendance;
        this.reports = reports;
        this.settings = settings;
        this.workstations = workstations;
        this.clock = clock;
    }

    /** HR / management / department manager dashboard for one day (default today). */
    public Map<String, Object> overview(LocalDate date, String departmentId) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate day = date == null ? now.toLocalDate() : date;
        boolean working = settings.isWorkingDay(day);
        int closeAfter = settings.getInt(SettingsService.CLOSE_AFTER);

        List<EmployeeInfo> staff = directory.activeEmployees().stream()
                .filter(e -> departmentId == null || departmentId.equals(e.departmentId())).toList();
        List<AttendanceRecordView> recs = attendance.search(new AttendanceQueryService.Filter(day, day, departmentId, null, null,
                null, "employee", "asc"), 0, 5000).items();
        Map<String, AttendanceRecordView> byEmp = new HashMap<>();
        recs.forEach(r -> byEmp.put(r.employeeId(), r));

        int scheduled = 0, present = 0, late = 0, absent = 0, missing = 0, inProgress = 0, checkedOut = 0, early = 0;
        int awaiting = 0, notStarted = 0, unrecorded = 0, onLeave = 0;
        Map<String, String> leaveToday = leave.onLeave(day);
        Map<String, int[]> perDept = new LinkedHashMap<>(); // scheduled, present, late, absent, missing
        Map<String, String> deptNames = new HashMap<>();
        for (EmployeeInfo e : staff) {
            if (!working || e.hireDate().isAfter(day)) continue;
            if (leaveToday.containsKey(e.employeeId()) && !byEmp.containsKey(e.employeeId())) {
                onLeave++; // approved leave: not expected, not absent
                continue;
            }
            scheduled++;
            int[] d = perDept.computeIfAbsent(e.departmentId(), k -> new int[5]);
            deptNames.put(e.departmentId(), e.departmentName());
            d[0]++;
            AttendanceRecordView r = byEmp.get(e.employeeId());
            Shift shift = AttendanceCalculator.shiftFor(day, e.start(), e.end());
            if (r == null) {
                if (now.isBefore(shift.start())) notStarted++;
                else if (now.isBefore(shift.end().plusMinutes(closeAfter))) awaiting++;
                else unrecorded++;
                continue;
            }
            countRecord(r, now, d);
            if (r.arrivalTime() != null) present++;
            if (r.late()) late++;
            if ("ABSENT".equals(r.status())) absent++;
            if ("MISSING_CHECKOUT".equals(r.status())
                    || ("IN_PROGRESS".equals(r.status()) && now.isAfter(r.scheduledEnd()))) missing++;
            if ("IN_PROGRESS".equals(r.status())) inProgress++;
            if (r.departureTime() != null) checkedOut++;
            if (r.earlyLeaveMinutes() != null && r.earlyLeaveMinutes() > 0) early++;
        }
        // records of employees that are inactive today still count in the totals
        for (AttendanceRecordView r : recs) {
            if (staff.stream().noneMatch(e -> e.employeeId().equals(r.employeeId()))) {
                scheduled++;
                if (r.arrivalTime() != null) present++;
                if (r.late()) late++;
                if ("ABSENT".equals(r.status())) absent++;
                if ("MISSING_CHECKOUT".equals(r.status())) missing++;
            }
        }
        int expectedSoFar = scheduled - notStarted;
        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("totalEmployees", staff.size());
        kpi.put("scheduled", scheduled);
        kpi.put("present", present);
        kpi.put("late", late);
        kpi.put("absent", absent);
        kpi.put("missingCheckout", missing);
        kpi.put("inProgress", inProgress);
        kpi.put("checkedOut", checkedOut);
        kpi.put("earlyLeaves", early);
        kpi.put("awaitingArrival", awaiting);
        kpi.put("notStartedYet", notStarted);
        kpi.put("noRecord", unrecorded);
        kpi.put("onLeave", onLeave);
        kpi.put("attendanceRate", expectedSoFar <= 0 ? null : Math.round(1000.0 * present / expectedSoFar) / 10.0);
        kpi.put("lateRate", present == 0 ? null : Math.round(1000.0 * late / present) / 10.0);

        List<Map<String, Object>> depts = new ArrayList<>();
        perDept.forEach((id, d) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("departmentId", id);
            m.put("departmentName", deptNames.get(id));
            m.put("scheduled", d[0]);
            m.put("present", d[1]);
            m.put("late", d[2]);
            m.put("absent", d[3]);
            m.put("missingCheckout", d[4]);
            m.put("attendanceRate", d[0] == 0 ? null : Math.round(1000.0 * d[1] / d[0]) / 10.0);
            depts.add(m);
        });

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("date", day.toString());
        out.put("now", now.toString());
        out.put("workingDay", working);
        out.put("departmentId", departmentId);
        out.put("kpis", kpi);
        out.put("departments", depts);
        out.put("recentActivity", recentActivity(day, departmentId));
        out.put("monthlyTrend", reports.trend(new ReportService.Period(day.withDayOfMonth(1).minusMonths(5), day, departmentId), "month"));
        out.put("dailyTrend", reports.trend(new ReportService.Period(day.minusDays(30), day, departmentId), "day"));
        out.put("dataRange", reports.dataRange());
        out.put("liveSince", settings.get(SettingsService.LIVE_SINCE));
        return out;
    }

    private static void countRecord(AttendanceRecordView r, LocalDateTime now, int[] d) {
        if (r.arrivalTime() != null) d[1]++;
        if (r.late()) d[2]++;
        if ("ABSENT".equals(r.status())) d[3]++;
        if ("MISSING_CHECKOUT".equals(r.status()) || ("IN_PROGRESS".equals(r.status()) && now.isAfter(r.scheduledEnd()))) d[4]++;
    }

    /** Latest arrivals and departures of the day. */
    private List<Map<String, Object>> recentActivity(LocalDate day, String departmentId) {
        String scope = departmentId == null ? "" : " AND e.department_id = ?";
        List<Object> args = new ArrayList<>();
        args.add(day);
        if (departmentId != null) args.add(departmentId);
        args.add(day);
        if (departmentId != null) args.add(departmentId);
        return jdbc.query("""
                SELECT * FROM (
                  SELECT r.record_id, r.employee_id, e.full_name, d.name AS dept, 'CHECK_IN' AS type, r.arrival_time AS at,
                         r.late_minutes AS minutes, r.source
                  FROM attendance_records r JOIN employees e ON e.employee_id = r.employee_id
                  JOIN departments d ON d.department_id = e.department_id
                  WHERE r.work_date = ? AND r.arrival_time IS NOT NULL""" + scope + """

                  UNION ALL
                  SELECT r.record_id, r.employee_id, e.full_name, d.name, 'CHECK_OUT', r.departure_time, r.early_leave_minutes, r.source
                  FROM attendance_records r JOIN employees e ON e.employee_id = r.employee_id
                  JOIN departments d ON d.department_id = e.department_id
                  WHERE r.work_date = ? AND r.departure_time IS NOT NULL""" + scope + """

                ) x ORDER BY at DESC LIMIT 12""",
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("recordId", rs.getLong(1));
                    m.put("employeeId", rs.getString(2));
                    m.put("employeeName", rs.getString(3));
                    m.put("departmentName", rs.getString(4));
                    m.put("type", rs.getString(5));
                    Timestamp t = rs.getTimestamp(6);
                    m.put("at", t == null ? null : t.toLocalDateTime().toString());
                    m.put("minutes", rs.getObject(7));
                    m.put("source", rs.getString(8));
                    return m;
                }, args.toArray());
    }

    /** Personal dashboard of the signed-in employee. */
    public Map<String, Object> me(String employeeId, HttpServletRequest req) {
        LocalDateTime now = LocalDateTime.now(clock);
        EmployeeInfo e = directory.get(employeeId);
        int early = settings.getInt(SettingsService.EARLY_WINDOW);

        // the shift that matters now: yesterday's night shift still running, otherwise today's
        Shift shift = AttendanceCalculator.shiftFor(now.toLocalDate(), e.start(), e.end());
        Shift yesterday = AttendanceCalculator.shiftFor(now.toLocalDate().minusDays(1), e.start(), e.end());
        if (now.isBefore(yesterday.end())) shift = yesterday;
        Shift current = shift;

        AttendanceRecordView today = attendance.search(new AttendanceQueryService.Filter(current.workDate(), current.workDate(), null,
                employeeId, null, null, null, null), 0, 1).items().stream().findFirst().orElse(null);
        boolean workingDay = settings.isWorkingDay(current.workDate());
        boolean windowOpen = !now.isBefore(current.start().minusMinutes(early)) && now.isBefore(current.end());
        boolean canCheckIn = e.active() && workingDay && windowOpen && today == null;
        boolean canCheckOut = e.active() && today != null && "IN_PROGRESS".equals(today.status());
        String hint;
        String leaveType = leave.approvedLeave(employeeId, current.workDate());
        if (!workingDay) hint = "Today is not a working day.";
        else if (today == null && leaveType != null) hint = "You are on approved leave today (" + leaveType.toLowerCase() + ").";
        else if (today == null && now.isBefore(current.start().minusMinutes(early)))
            hint = "Check-in opens at " + current.start().minusMinutes(early).toLocalTime() + ".";
        else if (today == null && !now.isBefore(current.end())) hint = "Your shift is over. If you worked, submit a correction request.";
        else if (today == null) hint = now.isAfter(current.start()) ? "You have not checked in yet — you are late." : "You can check in now.";
        else if (canCheckOut) hint = "You are checked in. Remember to check out when you leave.";
        else if ("MISSING_CHECKOUT".equals(today.status())) hint = "You did not check out. Submit a correction request.";
        else if ("ABSENT".equals(today.status())) hint = "You were recorded absent today.";
        else hint = "Your day is complete.";

        Map<String, Object> shiftMap = new LinkedHashMap<>();
        shiftMap.put("workDate", current.workDate().toString());
        shiftMap.put("scheduleId", e.scheduleId());
        shiftMap.put("scheduleName", e.scheduleName());
        shiftMap.put("start", current.start().toString());
        shiftMap.put("end", current.end().toString());
        shiftMap.put("graceMinutes", e.graceMinutes());

        LocalDate monthStart = now.toLocalDate().withDayOfMonth(1);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("now", now.toString());
        out.put("employee", e);
        out.put("shift", workingDay || today != null ? shiftMap : null); // no shift shown on a day off
        out.put("today", today);
        out.put("canCheckIn", canCheckIn);
        out.put("canCheckOut", canCheckOut);
        out.put("hint", hint);
        out.put("onLeave", leaveType);
        out.put("workstation", workstations.browserStatus(req, employeeId));
        out.put("monthStats", reports.employee(employeeId, new ReportService.Period(monthStart, now.toLocalDate(), null)));
        out.put("allTimeStats", reports.employee(employeeId, new ReportService.Period(null, null, null)));
        out.put("recent", attendance.search(new AttendanceQueryService.Filter(null, null, null, employeeId, null, null, "workDate",
                "desc"), 0, 10).items());
        out.put("pendingRequests", jdbc.queryForObject(
                "SELECT COUNT(*) FROM correction_requests WHERE employee_id = ? AND status = 'PENDING'", Integer.class, employeeId));
        return out;
    }
}
