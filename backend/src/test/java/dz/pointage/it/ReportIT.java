package dz.pointage.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import dz.pointage.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

/** Dashboards, reports and exports on the imported dataset. */
class ReportIT extends IntegrationTest {
    private static final String PERIOD = "from=2026-10-05&to=2026-11-03";

    @Test
    @DisplayName("REP-01 the company overview covers all 5214 records of the dataset period")
    void overview() throws Exception {
        Res r = login("management").get("/api/reports/overview?" + PERIOD);
        assertThat(r.status()).isEqualTo(200);
        JsonNode s = r.body().path("summary");
        assertThat(s.path("records").asInt()).isEqualTo(5214);
        assertThat(s.path("present").asInt() + s.path("absent").asInt()).isEqualTo(5214);
        assertThat(r.body().path("departments").size()).isEqualTo(12);
        assertThat(r.body().path("weekdays").size()).isEqualTo(5);
        int sum = 0;
        for (JsonNode d : r.body().path("departments")) sum += d.path("records").asInt();
        assertThat(sum).isEqualTo(5214);
    }

    @Test
    @DisplayName("REP-02 the dashboard KPIs for a dataset day match the database")
    void dashboard() throws Exception {
        Res r = login(accountWithRole("HR_MANAGER", 0)).get("/api/dashboard/overview?date=2026-10-14");
        assertThat(r.status()).isEqualTo(200);
        int absent = jdbc.queryForObject("SELECT COUNT(*) FROM attendance_records WHERE work_date = '2026-10-14' AND status = 'ABSENT'",
                Integer.class);
        assertThat(r.body().at("/kpis/absent").asInt()).isEqualTo(absent);
        assertThat(r.body().at("/kpis/totalEmployees").asInt()).isEqualTo(237);
    }

    @Test
    @DisplayName("REP-03 monthly report exported to Excel and PDF (real files)")
    void exports() throws Exception {
        Browser m = login("management");
        for (String format : new String[] {"xlsx", "pdf"}) {
            MvcResult res = mvc.perform(m.prepare(get("/api/reports/export?type=monthly&format=" + format + "&" + PERIOD))).andReturn();
            assertThat(res.getResponse().getStatus()).isEqualTo(200);
            byte[] body = res.getResponse().getContentAsByteArray();
            assertThat(body.length).isGreaterThan(1000);
            if (format.equals("xlsx")) assertThat(new String(body, 0, 2)).isEqualTo("PK");
            else assertThat(new String(body, 0, 4)).isEqualTo("%PDF");
            assertThat(res.getResponse().getHeader("Content-Disposition")).contains("attachment");
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs WHERE action = 'REPORT_EXPORTED'", Integer.class))
                .isGreaterThanOrEqualTo(2);
    }

    @Test
    @DisplayName("REP-04 repeated lateness and per-employee statistics")
    void lateness() throws Exception {
        Browser m = login("management");
        Res late = m.get("/api/reports/lateness?" + PERIOD + "&minDays=3");
        assertThat(late.status()).isEqualTo(200);
        JsonNode rows = late.body().isArray() ? late.body() : late.body().path("items");
        for (JsonNode row : rows) assertThat(row.path("lateDays").asInt()).isGreaterThanOrEqualTo(3);
        Res emp = m.get("/api/reports/employees/E0001?" + PERIOD);
        assertThat(emp.status()).isEqualTo(200);
        Res noPeriod = m.get("/api/reports/overview");     // regression: no period used to fail with a SQL error
        assertThat(noPeriod.status()).isEqualTo(200);
    }
}
