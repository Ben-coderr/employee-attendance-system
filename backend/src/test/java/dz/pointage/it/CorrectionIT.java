package dz.pointage.it;

import static org.assertj.core.api.Assertions.assertThat;

import dz.pointage.support.IntegrationTest;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Correction workflow: request, review, history, concurrency. */
class CorrectionIT extends IntegrationTest {

    @BeforeEach
    void clock() {
        at(LocalDateTime.of(2026, 12, 8, 10, 0));
    }

    private Map<String, Object> request(String day, String arrival, String departure, String reason) {
        Map<String, Object> m = new HashMap<>();
        m.put("workDate", day);
        m.put("requestedArrival", arrival);
        m.put("requestedDeparture", departure);
        m.put("reason", reason);
        return m;
    }

    private Map<String, Object> decision(boolean approve, String comment, int version) {
        Map<String, Object> m = new HashMap<>();
        m.put("approve", approve);
        m.put("comment", comment);
        m.put("version", version);
        return m;
    }

    @Test
    @DisplayName("COR-01 approved request corrects the record, keeps the history and notifies the employee")
    void approve() throws Exception {
        // a late day of an ordinary employee, inside the 60-day window
        Map<String, Object> before = jdbc.queryForMap("""
                SELECT r.record_id, r.employee_id, r.work_date, r.arrival_time, DATE_FORMAT(r.scheduled_start, '%Y-%m-%dT%H:%i:00') AS start
                FROM attendance_records r JOIN user_accounts u ON u.employee_id = r.employee_id
                WHERE r.status = 'LATE' AND u.role_code = 'EMPLOYEE' AND r.work_date >= '2026-10-12' AND r.employee_id > 'E0100'
                ORDER BY r.employee_id, r.work_date LIMIT 1""");
        String empId = (String) before.get("employee_id");
        String day = before.get("work_date").toString();
        Browser emp = login(user(empId));
        Res sub = emp.post("/api/corrections", request(day, (String) before.get("start"), null, "Badge reader was down this morning"));
        assertThat(sub.status()).isEqualTo(200);
        assertThat(sub.text("status")).isEqualTo("PENDING");
        long id = sub.body().path("requestId").asLong();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE type = 'CORRECTION_SUBMITTED' AND message LIKE ?",
                Integer.class, "%" + empId + "%")).isPositive();

        Res ok = login(accountWithRole("HR_MANAGER", 0)).post("/api/corrections/" + id + "/decision",
                decision(true, "Confirmed by the manager", sub.body().path("version").asInt()));
        assertThat(ok.status()).isEqualTo(200);
        assertThat(ok.text("status")).isEqualTo("APPROVED");

        Map<String, Object> after = jdbc.queryForMap("SELECT arrival_time, is_corrected, version FROM attendance_records WHERE record_id = ?",
                before.get("record_id"));
        assertThat(after.get("arrival_time").toString()).startsWith(((String) before.get("start")).substring(0, 16));
        assertThat(after.get("is_corrected")).isIn(true, 1, (byte) 1);
        Map<String, Object> hist = jdbc.queryForMap("SELECT old_arrival, new_arrival, corrected_by FROM attendance_corrections WHERE record_id = ?",
                before.get("record_id"));
        assertThat(String.valueOf(hist.get("old_arrival"))).isEqualTo(String.valueOf(before.get("arrival_time")));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications n JOIN user_accounts u ON u.user_id = n.recipient_user_id "
                + "WHERE u.username = ? AND n.type = 'CORRECTION_APPROVED'", Integer.class, user(empId))).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs WHERE action = 'ATTENDANCE_CORRECTED' AND entity_id = ?",
                Integer.class, String.valueOf(before.get("record_id")))).isPositive();
    }

    @Test
    @DisplayName("COR-02 validation: reason length, dates, one pending request per day")
    void validation() throws Exception {
        Browser emp = login("e0023");
        assertThat(emp.post("/api/corrections", request("2026-10-21", "2026-10-21T08:00:00", null, "short")).status()).isEqualTo(400);
        assertThat(emp.post("/api/corrections", request("2026-09-01", "2026-09-01T08:00:00", null, "This is far too old now")).code())
                .isEqualTo("TOO_OLD");
        assertThat(emp.post("/api/corrections", request("2026-12-20", "2026-12-20T08:00:00", null, "This day is in the future")).code())
                .isEqualTo("INVALID_DATE");
        assertThat(emp.post("/api/corrections", request("2026-10-21", "2026-10-21T08:00:00", "2026-10-21T07:00:00",
                "Departure before arrival")).code()).isEqualTo("INVALID_DEPARTURE");
        assertThat(emp.post("/api/corrections", request("2026-10-21", "2026-10-21T08:00:00", null, "First request for this day"))
                .status()).isEqualTo(200);
        assertThat(emp.post("/api/corrections", request("2026-10-21", "2026-10-21T08:05:00", null, "Second request same day"))
                .code()).isEqualTo("REQUEST_ALREADY_PENDING");
    }

    @Test
    @DisplayName("COR-03 two reviewers: the second decision on the same version is refused (optimistic locking)")
    void concurrentReview() throws Exception {
        Res sub = login("e0024").post("/api/corrections", request("2026-10-22", "2026-10-22T08:00:00", null, "Forgot to badge on arrival"));
        long id = sub.body().path("requestId").asLong();
        int v = sub.body().path("version").asInt();
        Browser hr1 = login(accountWithRole("HR_MANAGER", 0));
        Browser hr2 = login(accountWithRole("HR_ASSISTANT", 0));
        assertThat(hr1.post("/api/corrections/" + id + "/decision", decision(true, "ok", v)).status()).isEqualTo(200);
        Res second = hr2.post("/api/corrections/" + id + "/decision", decision(false, "duplicate review", v));
        assertThat(second.status()).isEqualTo(409);
        assertThat(second.code()).isEqualTo("ALREADY_PROCESSED");
        assertThat(jdbc.queryForObject("SELECT status FROM correction_requests WHERE request_id = ?", String.class, id))
                .isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("COR-04 a rejection needs a comment and leaves the record unchanged")
    void reject() throws Exception {
        Res sub = login("e0025").post("/api/corrections", request("2026-10-23", "2026-10-23T08:00:00", null, "Please change my arrival"));
        long id = sub.body().path("requestId").asLong();
        int v = sub.body().path("version").asInt();
        String before = jdbc.queryForObject("SELECT CONCAT_WS('|', arrival_time, status, version) FROM attendance_records "
                + "WHERE employee_id = 'E0025' AND work_date = '2026-10-23'", String.class);
        Browser hr = login(accountWithRole("HR_ASSISTANT", 0));
        assertThat(hr.post("/api/corrections/" + id + "/decision", decision(false, "", v)).code()).isEqualTo("COMMENT_REQUIRED");
        Res r = hr.post("/api/corrections/" + id + "/decision", decision(false, "No evidence of arrival at 08:00", v));
        assertThat(r.text("status")).isEqualTo("REJECTED");
        assertThat(jdbc.queryForObject("SELECT CONCAT_WS('|', arrival_time, status, version) FROM attendance_records "
                + "WHERE employee_id = 'E0025' AND work_date = '2026-10-23'", String.class)).isEqualTo(before);
    }

    @Test
    @DisplayName("COR-05 HR staff cannot approve their own request or correct their own attendance")
    void selfApproval() throws Exception {
        String hrUser = accountWithRole("HR_ASSISTANT", 1);
        Browser hr = login(hrUser);
        String emp = hrUser.toUpperCase();
        Res sub = hr.post("/api/corrections", request("2026-10-26", "2026-10-26T08:00:00", null, "My own badge did not work"));
        assertThat(sub.status()).isEqualTo(200);
        Res self = hr.post("/api/corrections/" + sub.body().path("requestId").asLong() + "/decision",
                decision(true, "approving myself", sub.body().path("version").asInt()));
        assertThat(self.code()).isEqualTo("SELF_APPROVAL_FORBIDDEN");
        long rec = jdbc.queryForObject("SELECT record_id FROM attendance_records WHERE employee_id = ? AND work_date = '2026-10-27'",
                Long.class, emp);
        int version = jdbc.queryForObject("SELECT version FROM attendance_records WHERE record_id = ?", Integer.class, rec);
        assertThat(hr.put("/api/attendance/" + rec + "/correction", Map.of("arrival", "2026-10-27T07:00:00",
                "reason", "self service", "version", version)).code()).isEqualTo("SELF_CORRECTION_FORBIDDEN");
    }

    @Test
    @DisplayName("COR-06 direct HR correction: invalid departure refused, stale version refused, history kept")
    void directCorrection() throws Exception {
        Browser hr = login(accountWithRole("HR_MANAGER", 0));
        long rec = jdbc.queryForObject("SELECT record_id FROM attendance_records WHERE employee_id = 'E0026' AND work_date = '2026-10-28'",
                Long.class);
        int v = jdbc.queryForObject("SELECT version FROM attendance_records WHERE record_id = ?", Integer.class, rec);
        assertThat(hr.put("/api/attendance/" + rec + "/correction", Map.of("arrival", "2026-10-28T08:00:00",
                "departure", "2026-10-28T07:00:00", "reason", "wrong order", "version", v)).code()).isEqualTo("INVALID_DEPARTURE");
        Res ok = hr.put("/api/attendance/" + rec + "/correction", Map.of("arrival", "2026-10-28T08:01:00",
                "departure", "2026-10-28T16:30:00", "reason", "Checked with CCTV log", "version", v));
        assertThat(ok.status()).isEqualTo(200);
        assertThat(hr.put("/api/attendance/" + rec + "/correction", Map.of("arrival", "2026-10-28T08:02:00",
                "reason", "second edit on old version", "version", v)).code()).isEqualTo("STALE_RECORD");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM attendance_corrections WHERE record_id = ?", Integer.class, rec))
                .isEqualTo(1);
        Res detail = hr.get("/api/attendance/" + rec);
        assertThat(detail.body().path("corrections").size()).isEqualTo(1);
    }

    @Test
    @DisplayName("COR-07 an employee can cancel their own pending request, not someone else's")
    void cancel() throws Exception {
        Res sub = login("e0027").post("/api/corrections", request("2026-10-29", "2026-10-29T08:00:00", null, "Badge not read at entry"));
        long id = sub.body().path("requestId").asLong();
        assertThat(login("e0028").post("/api/corrections/" + id + "/cancel", null).status()).isEqualTo(403);
        Res c = login("e0027").post("/api/corrections/" + id + "/cancel", null);
        assertThat(c.status()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT status FROM correction_requests WHERE request_id = ?", String.class, id))
                .isEqualTo("CANCELLED");
    }
}
