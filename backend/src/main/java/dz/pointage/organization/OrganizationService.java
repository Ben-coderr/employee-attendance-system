package dz.pointage.organization;

import dz.pointage.audit.AuditService;
import dz.pointage.common.ApiException;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.CurrentUser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Departments and work schedules. */
@Service
public class OrganizationService {
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public OrganizationService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    // ------------------------------------------------------------------ departments

    public record DepartmentView(String departmentId, String name, String managerEmployeeId, String managerName,
                                 long activeEmployees, long totalEmployees, long records, Double attendanceRate,
                                 Double lateRate, Double absenceRate, long missingCheckouts) {}

    /** Departments with employee counts and attendance statistics for the period (all data when no period). */
    public List<DepartmentView> departments(LocalDate from, LocalDate to) {
        AppUserDetails u = CurrentUser.get();
        List<Object> args = new ArrayList<>();
        String period = "";
        if (from != null) { period += " AND r.work_date >= ?"; args.add(from); }
        if (to != null) { period += " AND r.work_date <= ?"; args.add(to); }
        String scope = "";
        if (!u.isCompanyWide() && u.departmentScope() != null) {
            scope = " WHERE d.department_id = ?";
            args.add(u.departmentScope());
        } else if (!u.isCompanyWide()) {
            throw ApiException.forbidden("FORBIDDEN", "You do not have access to department statistics");
        }
        return jdbc.query("""
                SELECT d.department_id, d.name, d.manager_employee_id, m.full_name AS manager_name,
                       (SELECT COUNT(*) FROM employees e WHERE e.department_id = d.department_id AND e.status = 'ACTIVE') AS active_emp,
                       (SELECT COUNT(*) FROM employees e WHERE e.department_id = d.department_id) AS total_emp,
                       COUNT(r.record_id) AS records,
                       AVG(r.arrival_time IS NOT NULL) AS attendance_rate,
                       AVG(COALESCE(r.late_minutes, 0) > 0) AS late_rate,
                       AVG(r.status = 'ABSENT') AS absence_rate,
                       COALESCE(SUM(r.status = 'MISSING_CHECKOUT'), 0) AS missing
                FROM departments d
                LEFT JOIN employees m ON m.employee_id = d.manager_employee_id
                LEFT JOIN employees e2 ON e2.department_id = d.department_id
                LEFT JOIN attendance_records r ON r.employee_id = e2.employee_id""" + period + scope + """

                GROUP BY d.department_id, d.name, d.manager_employee_id, m.full_name
                ORDER BY d.department_id""",
                (rs, i) -> new DepartmentView(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getLong(5), rs.getLong(6), rs.getLong(7), pct(rs.getObject(8)), pct(rs.getObject(9)),
                        pct(rs.getObject(10)), rs.getLong(11)), args.toArray());
    }

    @Transactional
    public void createDepartment(String id, String name, String managerEmployeeId) {
        if (id == null || !id.trim().toUpperCase().matches("^[A-Z0-9-]{2,10}$")) {
            throw ApiException.badRequest("BAD_DEPARTMENT_ID", "Use 2–10 letters/digits, e.g. D13");
        }
        if (name == null || name.isBlank()) throw ApiException.badRequest("NAME_REQUIRED", "Enter the department name");
        jdbc.update("INSERT INTO departments (department_id, name) VALUES (?, ?)", id.trim().toUpperCase(), name.trim());
        audit.log("DEPARTMENT_CREATED", "DEPARTMENT", id.trim().toUpperCase(), name.trim());
        if (managerEmployeeId != null && !managerEmployeeId.isBlank()) setManager(id.trim().toUpperCase(), managerEmployeeId);
    }

    @Transactional
    public void updateDepartment(String id, String name, String managerEmployeeId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM departments WHERE department_id = ?", Integer.class, id);
        if (n == null || n == 0) throw ApiException.notFound("Department " + id);
        if (name != null && !name.isBlank()) {
            jdbc.update("UPDATE departments SET name = ? WHERE department_id = ?", name.trim(), id);
            audit.log("DEPARTMENT_UPDATED", "DEPARTMENT", id, "name=" + name.trim());
        }
        if (managerEmployeeId != null) setManager(id, managerEmployeeId);
    }

    /**
     * Designates the department manager. Their account gets the DEPT_MANAGER role if it was a plain
     * EMPLOYEE account; the previous manager goes back to EMPLOYEE when they manage no other department.
     */
    private void setManager(String deptId, String managerEmployeeId) {
        String newMgr = managerEmployeeId.isBlank() ? null : managerEmployeeId.trim().toUpperCase();
        String old = jdbc.queryForObject("SELECT manager_employee_id FROM departments WHERE department_id = ?", String.class, deptId);
        if (newMgr != null) {
            String dep = jdbc.query("SELECT department_id FROM employees WHERE employee_id = ? AND status = 'ACTIVE'",
                    rs -> rs.next() ? rs.getString(1) : null, newMgr);
            if (dep == null) throw ApiException.badRequest("UNKNOWN_EMPLOYEE", "Choose an active employee");
            if (!dep.equals(deptId)) throw ApiException.badRequest("WRONG_DEPARTMENT", "The manager must belong to the department");
        }
        jdbc.update("UPDATE departments SET manager_employee_id = ? WHERE department_id = ?", newMgr, deptId);
        if (newMgr != null) {
            int promoted = jdbc.update("UPDATE user_accounts SET role_code = 'DEPT_MANAGER' WHERE employee_id = ? AND role_code = 'EMPLOYEE'", newMgr);
            if (promoted > 0) audit.log("ROLE_CHANGED", "USER", newMgr, "EMPLOYEE -> DEPT_MANAGER (department manager of " + deptId + ")");
        }
        if (old != null && !old.equals(newMgr)) {
            Integer still = jdbc.queryForObject("SELECT COUNT(*) FROM departments WHERE manager_employee_id = ?", Integer.class, old);
            if (still != null && still == 0) {
                int demoted = jdbc.update("UPDATE user_accounts SET role_code = 'EMPLOYEE' WHERE employee_id = ? AND role_code = 'DEPT_MANAGER'", old);
                if (demoted > 0) audit.log("ROLE_CHANGED", "USER", old, "DEPT_MANAGER -> EMPLOYEE (no longer manager of " + deptId + ")");
            }
        }
        audit.log("DEPARTMENT_MANAGER_SET", "DEPARTMENT", deptId, (old == null ? "none" : old) + " -> " + (newMgr == null ? "none" : newMgr));
    }

    // ------------------------------------------------------------------ work schedules

    public record ScheduleView(String scheduleId, String name, LocalTime startTime, LocalTime endTime, BigDecimal plannedHours,
                               int graceMinutes, boolean crossesMidnight, boolean active, long employees) {}

    public List<ScheduleView> schedules() {
        return jdbc.query("""
                SELECT s.schedule_id, s.name, s.start_time, s.end_time, s.planned_hours, s.grace_minutes, s.crosses_midnight, s.active,
                       (SELECT COUNT(*) FROM employees e WHERE e.schedule_id = s.schedule_id AND e.status = 'ACTIVE') AS employees
                FROM work_schedules s ORDER BY s.start_time, s.schedule_id""",
                (rs, i) -> new ScheduleView(rs.getString(1), rs.getString(2), rs.getTime(3).toLocalTime(),
                        rs.getTime(4).toLocalTime(), rs.getBigDecimal(5), rs.getInt(6), rs.getBoolean(7), rs.getBoolean(8),
                        rs.getLong(9)));
    }

    public record ScheduleInput(String scheduleId, String name, LocalTime startTime, LocalTime endTime, BigDecimal plannedHours,
                                Integer graceMinutes, Boolean active) {}

    @Transactional
    public void saveSchedule(String id, ScheduleInput in, boolean create) {
        if (in.name() == null || in.name().isBlank()) throw ApiException.badRequest("NAME_REQUIRED", "Enter the schedule name");
        if (in.startTime() == null || in.endTime() == null) throw ApiException.badRequest("TIMES_REQUIRED", "Enter start and end times");
        if (in.startTime().equals(in.endTime())) throw ApiException.badRequest("BAD_TIMES", "Start and end cannot be equal");
        BigDecimal hours = in.plannedHours();
        if (hours == null) {
            long mins = java.time.Duration.between(in.startTime(), in.endTime()).toMinutes();
            if (mins <= 0) mins += 24 * 60;
            hours = BigDecimal.valueOf(mins / 60.0).setScale(2, java.math.RoundingMode.HALF_UP);
        }
        int grace = in.graceMinutes() == null ? 0 : in.graceMinutes();
        if (create) {
            String sid = in.scheduleId() == null ? "" : in.scheduleId().trim().toUpperCase();
            if (!sid.matches("^[A-Z0-9-]{3,20}$")) throw ApiException.badRequest("BAD_SCHEDULE_ID", "Use an ID like DAY-0900");
            jdbc.update("""
                    INSERT INTO work_schedules (schedule_id, name, start_time, end_time, planned_hours, grace_minutes)
                    VALUES (?, ?, ?, ?, ?, ?)""", sid, in.name().trim(), in.startTime(), in.endTime(), hours, grace);
            audit.log("SCHEDULE_CREATED", "SCHEDULE", sid, in.name().trim() + " " + in.startTime() + "–" + in.endTime());
        } else {
            int n = jdbc.update("""
                    UPDATE work_schedules SET name = ?, start_time = ?, end_time = ?, planned_hours = ?, grace_minutes = ?,
                           active = COALESCE(?, active) WHERE schedule_id = ?""",
                    in.name().trim(), in.startTime(), in.endTime(), hours, grace, in.active(), id);
            if (n == 0) throw ApiException.notFound("Schedule " + id);
            audit.log("SCHEDULE_UPDATED", "SCHEDULE", id, in.name().trim() + " " + in.startTime() + "–" + in.endTime()
                    + ", grace " + grace + " min. Existing attendance records keep their original schedule.");
        }
    }

    /** Assigns a schedule to several employees at once (future attendance only). */
    @Transactional
    public int assignSchedule(String scheduleId, List<String> employeeIds) {
        Integer s = jdbc.queryForObject("SELECT COUNT(*) FROM work_schedules WHERE schedule_id = ? AND active = TRUE", Integer.class, scheduleId);
        if (s == null || s == 0) throw ApiException.badRequest("UNKNOWN_SCHEDULE", "Choose an active work schedule");
        int total = 0;
        for (String e : employeeIds) {
            total += jdbc.update("UPDATE employees SET schedule_id = ?, version = version + 1 WHERE employee_id = ? AND schedule_id <> ?",
                    scheduleId, e, scheduleId);
        }
        audit.log("SCHEDULE_ASSIGNED", "SCHEDULE", scheduleId, total + " employee(s): " + String.join(", ", employeeIds));
        return total;
    }

    private static Double pct(Object v) {
        return v == null ? null : Math.round(((Number) v).doubleValue() * 1000) / 10.0;
    }
}
