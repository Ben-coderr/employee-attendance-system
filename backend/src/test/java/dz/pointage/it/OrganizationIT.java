package dz.pointage.it;

import dz.pointage.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Employee identifier encoding: E + 4-digit sequence (docs/09 §9.8). */
class OrganizationIT extends IntegrationTest {

    private Map<String, Object> newEmployee(String id) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (id != null) m.put("employeeId", id);
        m.put("fullName", "Encoding Test");
        m.put("departmentId", "D03");
        m.put("jobTitle", "Analyst");
        m.put("employmentType", "Permanent");
        m.put("scheduleId", "DAY-0800");
        m.put("hireDate", "2026-12-01");
        return m;
    }

    @Test
    @DisplayName("ENC-01 A new employee without an ID receives the next code E + 4 digits; a malformed ID is refused")
    void idEncoding() throws Exception {
        Browser hr = login(accountWithRole("HR_MANAGER", 0));
        String expected = String.format("E%04d", jdbc.queryForObject(
                "SELECT MAX(CAST(SUBSTRING(employee_id, 2) AS UNSIGNED)) FROM employees WHERE employee_id REGEXP '^E[0-9]+$'",
                Integer.class) + 1);
        Res created = hr.post("/api/employees", newEmployee(null));
        try {
            assertThat(created.status()).isEqualTo(200);
            assertThat(created.text("employeeId")).isEqualTo(expected).matches("^E[0-9]{4}$");

            for (String bad : new String[]{"X1234", "E12", "E12345", "EMP01"}) {
                Res r = hr.post("/api/employees", newEmployee(bad));
                assertThat(r.status()).as(bad).isEqualTo(400);
                assertThat(r.code()).isEqualTo("BAD_EMPLOYEE_ID");
            }
            Res employee = login(spareAccount(7)).post("/api/employees", newEmployee(null));
            assertThat(employee.status()).isEqualTo(403);
        } finally {
            // keep the shared dataset counts (237 active employees) intact for the other test classes
            jdbc.update("DELETE FROM employees WHERE full_name = 'Encoding Test'");
        }
    }
}
