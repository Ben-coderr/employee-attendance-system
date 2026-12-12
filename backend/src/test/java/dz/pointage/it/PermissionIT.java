package dz.pointage.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.fasterxml.jackson.databind.JsonNode;
import dz.pointage.support.IntegrationTest;
import java.time.LocalDateTime;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/** Role-based access control: the backend refuses what the role does not allow, whatever the UI shows. */
class PermissionIT extends IntegrationTest {

    @BeforeEach
    void clock() {
        at(LocalDateTime.of(2026, 12, 8, 10, 0));
    }

    private long recordOf(String emp, String day) {
        return jdbc.queryForObject("SELECT record_id FROM attendance_records WHERE employee_id = ? AND work_date = ?",
                Long.class, emp, day);
    }

    private String managerOf(String dept) {
        return jdbc.queryForObject("SELECT LOWER(manager_employee_id) FROM departments WHERE department_id = ?", String.class, dept);
    }

    @Test
    @DisplayName("PERM-01 an employee sees only their own attendance")
    void employeeScope() throws Exception {
        Browser e = login("e0001");
        assertThat(e.get("/api/attendance?employeeId=E0002").status()).isEqualTo(403);
        assertThat(e.get("/api/attendance/" + recordOf("E0002", "2026-10-14")).status()).isIn(403, 404);
        assertThat(e.get("/api/attendance/" + recordOf("E0001", "2026-10-14")).status()).isEqualTo(200);
        Res mine = e.get("/api/attendance?from=2026-10-01&to=2026-11-30&size=200");
        assertThat(mine.status()).isEqualTo(200);
        for (JsonNode r : mine.body().path("items")) assertThat(r.path("employeeId").asText()).isEqualTo("E0001");
        assertThat(mine.body().path("total").asInt()).isEqualTo(
                jdbc.queryForObject("SELECT COUNT(*) FROM attendance_records WHERE employee_id = 'E0001' "
                        + "AND work_date BETWEEN '2026-10-01' AND '2026-11-30'", Integer.class));
    }

    @Test
    @DisplayName("PERM-02 a department manager sees only their department")
    void managerScope() throws Exception {
        Browser m = login(managerOf("D12"));
        Res list = m.get("/api/attendance?from=2026-10-14&to=2026-10-14&size=200");
        assertThat(list.status()).isEqualTo(200);
        assertThat(list.body().path("items").size()).isPositive();
        for (JsonNode r : list.body().path("items")) assertThat(r.path("departmentId").asText()).isEqualTo("D12");
        String otherDeptEmp = jdbc.queryForObject("SELECT employee_id FROM employees WHERE department_id = 'D05' LIMIT 1", String.class);
        assertThat(m.get("/api/attendance/" + recordOf(otherDeptEmp, "2026-10-14")).status()).isIn(403, 404);
        assertThat(m.get("/api/attendance?departmentId=D05").status()).isEqualTo(403);
        Res ov = m.get("/api/reports/overview?from=2026-10-05&to=2026-11-03");
        assertThat(ov.status()).isEqualTo(200);
        for (JsonNode d : ov.body().path("departments")) assertThat(d.path("departmentId").asText()).isEqualTo("D12");
    }

    @Test
    @DisplayName("PERM-03 only HR can correct attendance (not the manager, management or the employee)")
    void onlyHrCorrects() throws Exception {
        long id = recordOf("E0011", "2026-10-15");
        int version = jdbc.queryForObject("SELECT version FROM attendance_records WHERE record_id = ?", Integer.class, id);
        Map<String, Object> body = Map.of("arrival", "2026-10-15T08:00:00", "reason", "Badge reader failure", "version", version);
        String dept = jdbc.queryForObject("SELECT department_id FROM employees WHERE employee_id = 'E0011'", String.class);
        assertThat(login(managerOf(dept)).put("/api/attendance/" + id + "/correction", body).status()).isEqualTo(403);
        assertThat(login("management").put("/api/attendance/" + id + "/correction", body).status()).isEqualTo(403);
        assertThat(login("e0011").put("/api/attendance/" + id + "/correction", body).status()).isEqualTo(403);
        assertThat(admin().put("/api/attendance/" + id + "/correction", body).status()).isEqualTo(403);
        Res ok = login(accountWithRole("HR_ASSISTANT", 0)).put("/api/attendance/" + id + "/correction", body);
        assertThat(ok.status()).isEqualTo(200);
    }

    @Test
    @DisplayName("PERM-04 only the IT administrator manages user accounts")
    void users() throws Exception {
        assertThat(admin().get("/api/users").status()).isEqualTo(200);
        assertThat(login(accountWithRole("HR_MANAGER", 0)).get("/api/users").status()).isEqualTo(403);
        assertThat(login("e0001").get("/api/users").status()).isEqualTo(403);
        assertThat(login("management").post("/api/users", Map.of("username", "intruder", "role", "IT_ADMIN")).status())
                .isEqualTo(403);
    }

    @Test
    @DisplayName("PERM-05 only the IT administrator imports Excel data")
    void importRestricted() throws Exception {
        Browser hr = login(accountWithRole("HR_MANAGER", 0));
        MockMultipartFile f = new MockMultipartFile("file", "x.xlsx", "application/octet-stream", new byte[] {1, 2, 3});
        assertThat(call(hr.prepare(multipart("/api/import").file(f)).with(csrf())).status()).isEqualTo(403);
    }

    @Test
    @DisplayName("PERM-06 employees cannot open company reports, audit or settings")
    void employeeRestricted() throws Exception {
        Browser e = login("e0001");
        assertThat(e.get("/api/reports/overview").status()).isEqualTo(403);
        assertThat(e.get("/api/dashboard/overview").status()).isEqualTo(403);
        assertThat(e.get("/api/audit").status()).isEqualTo(403);
        assertThat(e.get("/api/settings").status()).isEqualTo(403);
        assertThat(e.get("/api/employees/E0002").status()).isEqualTo(403);
        assertThat(login("management").get("/api/reports/overview").status()).isEqualTo(200);
    }

    @Test
    @DisplayName("PERM-07 personal data (phone, commute) is decrypted for the HR manager only")
    void personalData() throws Exception {
        JsonNode mgr = login(accountWithRole("HR_MANAGER", 0)).get("/api/employees/E0001").body();
        JsonNode asst = login(accountWithRole("HR_ASSISTANT", 0)).get("/api/employees/E0001").body();
        assertThat(mgr.findValue("commuteDistance").isNull()).isFalse();
        assertThat(asst.findValue("commuteDistance") == null || asst.findValue("commuteDistance").isNull()).isTrue();
        String stored = jdbc.queryForObject("SELECT commute_distance_enc FROM employees WHERE employee_id = 'E0001'", String.class);
        assertThat(stored).isNotEqualTo(mgr.findValue("commuteDistance").asText());
    }

    @Test
    @DisplayName("PERM-08 only the IT administrator changes system settings")
    void settingsRestricted() throws Exception {
        Browser hr = login(accountWithRole("HR_MANAGER", 0));
        assertThat(hr.get("/api/settings").status()).isEqualTo(200);
        assertThat(hr.put("/api/settings/attendance.repeated_late_threshold", Map.of("value", "10")).status()).isEqualTo(403);
        assertThat(admin().put("/api/settings/system.live_since", Map.of("value", "2020-01-01")).status()).isIn(400, 403, 409);
    }
}
