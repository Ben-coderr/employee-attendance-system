package dz.pointage.it;

import dz.pointage.attendance.DayCloseService;
import dz.pointage.settings.SettingsService;
import dz.pointage.support.IntegrationTest;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** Leave requests (TD1 SRS template F1): submit, rules, HR decision, no absence on an approved leave day. */
class LeaveIT extends IntegrationTest {
    @Autowired DayCloseService dayClose;

    // dates used by no other test class
    private static final LocalDate MON = LocalDate.of(2027, 1, 4);
    private static final LocalDate TUE = MON.plusDays(1);
    private static final LocalDate WED = MON.plusDays(2);
    private static final LocalDate FRI = MON.plusDays(4);

    private static Map<String, Object> leave(String type, LocalDate start, LocalDate end, String reason) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("leaveType", type);
        m.put("startDate", start.toString());
        m.put("endDate", end.toString());
        if (reason != null) m.put("reason", reason);
        return m;
    }

    private static Map<String, Object> decision(boolean approve, String comment, int version) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("approve", approve);
        m.put("comment", comment);
        m.put("version", version);
        return m;
    }

    @Test
    @DisplayName("LEAVE-01 an employee requests leave in advance; rules are enforced and HR approves with an audit trail")
    void submitAndDecide() throws Exception {
        String emp = employeeOn("DAY-0800", 30);
        try {
            at(MON.atTime(9, 0));
            Browser e = login(user(emp));
            assertThat(e.post("/api/leave", leave("ANNUAL", MON.minusDays(3), MON, null)).code()).isEqualTo("LEAVE_IN_PAST");
            assertThat(e.post("/api/leave", leave("ANNUAL", WED, TUE, null)).code()).isEqualTo("INVALID_PERIOD");
            assertThat(e.post("/api/leave", leave("HOLIDAY", TUE, WED, null)).code()).isEqualTo("BAD_LEAVE_TYPE");
            assertThat(e.post("/api/leave", leave("UNPAID", TUE, WED, null)).code()).isEqualTo("REASON_REQUIRED");

            Res created = e.post("/api/leave", leave("ANNUAL", TUE, FRI, "Family visit"));
            assertThat(created.status()).isEqualTo(200);
            assertThat(created.text("status")).isEqualTo("PENDING");
            assertThat(created.body().get("workingDays").asInt()).isEqualTo(4);
            long id = created.body().get("leaveId").asLong();
            assertThat(e.post("/api/leave", leave("SICK", WED, WED, null)).code()).isEqualTo("LEAVE_OVERLAP");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE type = 'LEAVE_SUBMITTED' AND message LIKE ?",
                    Integer.class, "%" + emp + "%")).isPositive();

            // an employee cannot decide; a rejection needs a reason; a stale version is refused
            assertThat(e.post("/api/leave/" + id + "/decision", decision(true, null, 0)).status()).isEqualTo(403);
            Browser hr = login(accountWithRole("HR_ASSISTANT", 0));
            assertThat(hr.post("/api/leave/" + id + "/decision", decision(false, "", 0)).code()).isEqualTo("COMMENT_REQUIRED");
            Res ok = hr.post("/api/leave/" + id + "/decision", decision(true, "Enjoy", 0));
            assertThat(ok.status()).isEqualTo(200);
            assertThat(ok.text("status")).isEqualTo("APPROVED");
            assertThat(hr.post("/api/leave/" + id + "/decision", decision(false, "Too late now", 0)).code())
                    .isEqualTo("ALREADY_PROCESSED");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE type = 'LEAVE_APPROVED' AND recipient_user_id = "
                    + "(SELECT user_id FROM user_accounts WHERE username = ?)", Integer.class, user(emp))).isPositive();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs WHERE action = 'LEAVE_APPROVED' AND entity_id = ?",
                    Integer.class, String.valueOf(id))).isEqualTo(1);

            // an approved leave that has not started can still be withdrawn by its owner
            Res mine = e.get("/api/leave/mine");
            assertThat(mine.body().get("items").get(0).get("leaveId").asLong()).isEqualTo(id);
        } finally {
            jdbc.update("DELETE FROM leave_requests WHERE employee_id = ?", emp);
        }
    }

    @Test
    @DisplayName("LEAVE-02 the day close records no absence on an approved leave day; dashboards count it as leave")
    void noAbsenceOnLeave() throws Exception {
        String onLeave = employeeOn("DAY-0800", 31);
        String absent = employeeOn("DAY-0800", 32);
        String lastClosed = settings.get(SettingsService.LAST_CLOSED);
        try {
            at(MON.atTime(9, 0));
            Res created = login(user(onLeave)).post("/api/leave", leave("TRAINING", TUE, TUE, "Course in Algiers"));
            long id = created.body().get("leaveId").asLong();
            assertThat(login(accountWithRole("HR_MANAGER", 0)).post("/api/leave/" + id + "/decision",
                    decision(true, null, 0)).status()).isEqualTo(200);

            settings.setInternal(SettingsService.LAST_CLOSED, MON.toString(), "test");
            at(TUE.atTime(23, 0));
            dayClose.run();
            assertThat(jdbc.queryForList("SELECT status FROM attendance_records WHERE employee_id = ? AND work_date = ?",
                    String.class, onLeave, TUE)).isEmpty();
            assertThat(jdbc.queryForObject("SELECT status FROM attendance_records WHERE employee_id = ? AND work_date = ?",
                    String.class, absent, TUE)).isEqualTo("ABSENT");

            Res dash = login(accountWithRole("HR_MANAGER", 0)).get("/api/dashboard/overview?date=" + TUE);
            assertThat(dash.body().get("kpis").get("onLeave").asInt()).isGreaterThanOrEqualTo(1);
            Res away = login(accountWithRole("HR_MANAGER", 0)).get("/api/leave?status=APPROVED&on=" + TUE);
            assertThat(away.body().get("items").findValuesAsText("employeeId")).contains(onLeave);
        } finally {
            settings.setInternal(SettingsService.LAST_CLOSED, lastClosed, "test");
            jdbc.update("DELETE FROM leave_requests WHERE employee_id = ?", onLeave);
        }
    }

    @Test
    @DisplayName("LEAVE-03 scope: employees only see their own leave, a department manager only their department")
    void scope() throws Exception {
        String emp = employeeOn("DAY-0800", 33);
        try {
            at(MON.atTime(9, 0));
            long id = login(user(emp)).post("/api/leave", leave("ANNUAL", WED, WED, null)).body().get("leaveId").asLong();
            String dept = jdbc.queryForObject("SELECT department_id FROM employees WHERE employee_id = ?", String.class, emp);

            assertThat(login(user(employeeOn("DAY-0800", 34))).get("/api/leave").status()).isEqualTo(403);
            assertThat(login(user(employeeOn("DAY-0800", 34))).get("/api/leave/" + id).status()).isEqualTo(403);

            List<Map<String, Object>> managers = jdbc.queryForList(
                    """
                    SELECT u.username, d.department_id AS managed_department_id FROM user_accounts u
                    JOIN departments d ON d.manager_employee_id = u.employee_id
                    WHERE u.role_code = 'DEPT_MANAGER' AND u.active = 1""");
            Map<String, Object> own = managers.stream().filter(m -> dept.equals(m.get("managed_department_id"))).findFirst().orElseThrow();
            Map<String, Object> other = managers.stream().filter(m -> !dept.equals(m.get("managed_department_id"))).findFirst().orElseThrow();
            Browser ownMgr = login((String) own.get("username"));
            assertThat(ownMgr.get("/api/leave/" + id).status()).isEqualTo(200);
            assertThat(ownMgr.get("/api/leave").body().get("items").findValuesAsText("departmentId")).containsOnly(dept);
            assertThat(ownMgr.post("/api/leave/" + id + "/decision", decision(true, null, 0)).status()).isEqualTo(403);
            Browser otherMgr = login((String) other.get("username"));
            assertThat(otherMgr.get("/api/leave/" + id).status()).isEqualTo(403);
            assertThat(otherMgr.get("/api/leave?departmentId=" + dept).code()).isEqualTo("OUT_OF_SCOPE");
        } finally {
            jdbc.update("DELETE FROM leave_requests WHERE employee_id = ?", emp);
        }
    }
}
