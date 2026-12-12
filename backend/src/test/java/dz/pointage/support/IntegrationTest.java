package dz.pointage.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dz.pointage.settings.SettingsService;
import jakarta.servlet.http.Cookie;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Base class of the integration tests: the whole application (REST API, security, services, MySQL
 * test database with the real Flyway schema and the real Excel dataset) with a controllable clock.
 * Requests go through the real login, session, CSRF and role checks.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestConfig.class)
public abstract class IntegrationTest {
    public static final String PASSWORD = "TestPass2026";
    public static final String ADMIN_PASSWORD = "ItTest2026x";

    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected MutableClock clock;
    @Autowired protected ObjectMapper json;
    @Autowired protected SettingsService settings;

    /** A response: HTTP status, parsed JSON body and cookies. */
    public record Res(int status, JsonNode body, MockHttpServletResponse raw) {
        public String code() {
            return body.path("code").asText();
        }

        public String text(String field) {
            return body.path(field).asText();
        }

        public Cookie cookie(String name) {
            return raw.getCookie(name);
        }
    }

    /** A signed-in browser: its session and (optionally) its workstation cookie. */
    public final class Browser {
        public final MockHttpSession session;
        public Cookie workstation;

        Browser(MockHttpSession session) {
            this.session = session;
        }

        public Res get(String url) throws Exception {
            return call(prepare(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url)));
        }

        public Res post(String url, Object body) throws Exception {
            return call(prepare(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(toJson(body)));
        }

        public Res put(String url, Object body) throws Exception {
            return call(prepare(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(toJson(body)));
        }

        public MockHttpServletRequestBuilder prepare(MockHttpServletRequestBuilder b) {
            b.session(session);
            if (workstation != null) b.cookie(workstation);
            return b;
        }
    }

    protected String toJson(Object body) throws Exception {
        if (body == null) return "{}";
        if (body instanceof String s) return s;
        return json.writeValueAsString(body);
    }

    protected Res call(MockHttpServletRequestBuilder b) throws Exception {
        MvcResult r = mvc.perform(b).andReturn();
        String content = r.getResponse().getContentAsString();
        JsonNode node = content.isBlank() || !content.trim().startsWith("{") && !content.trim().startsWith("[")
                ? json.createObjectNode() : json.readTree(content);
        return new Res(r.getResponse().getStatus(), node, r.getResponse());
    }

    /** Signs in through POST /api/auth/login (no session needed before). */
    protected Res tryLogin(String username, String password) throws Exception {
        return call(post("/api/auth/login").with(csrf()).session(new MockHttpSession()).contentType(MediaType.APPLICATION_JSON)
                .content(toJson(java.util.Map.of("username", username, "password", password))));
    }

    protected Browser login(String username, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        MvcResult r = mvc.perform(post("/api/auth/login").with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                .content(toJson(java.util.Map.of("username", username, "password", password)))).andReturn();
        if (r.getResponse().getStatus() != 200) {
            throw new AssertionError("login " + username + " failed: " + r.getResponse().getContentAsString());
        }
        return new Browser((MockHttpSession) r.getRequest().getSession());
    }

    protected Browser login(String username) throws Exception {
        return login(username, PASSWORD);
    }

    protected Browser admin() throws Exception {
        return login("admin", ADMIN_PASSWORD);
    }

    protected Res anonymousGet(String url) throws Exception {
        return call(get(url));
    }

    protected void at(LocalDateTime t) {
        clock.set(t);
    }

    /** Active employees with an EMPLOYEE account on a schedule, in ID order: each test takes its own. */
    private static final java.util.Map<String, List<String>> BY_SCHEDULE = new java.util.concurrent.ConcurrentHashMap<>();

    /** Taken once from the imported data, so the choice stays stable when a test moves an employee. */
    protected String employeeOn(String scheduleId, int index) {
        List<String> ids = BY_SCHEDULE.computeIfAbsent(scheduleId, k -> jdbc.queryForList("""
                SELECT e.employee_id FROM employees e JOIN user_accounts u ON u.employee_id = e.employee_id
                WHERE e.schedule_id = ? AND e.status = 'ACTIVE' AND u.role_code = 'EMPLOYEE' AND u.active = 1
                ORDER BY e.employee_id""", String.class, k));
        return ids.get(index);
    }

    /** Ordinary employee accounts taken from the end of the list: reserved for tests that change accounts. */
    protected String spareAccount(int index) {
        return jdbc.queryForList("SELECT u.username FROM user_accounts u JOIN employees e ON e.employee_id = u.employee_id "
                + "WHERE u.role_code = 'EMPLOYEE' AND e.status = 'ACTIVE' ORDER BY u.username DESC", String.class).get(index);
    }

    protected String user(String employeeId) {
        return employeeId.toLowerCase();
    }

    protected String accountWithRole(String role, int index) {
        return jdbc.queryForList("SELECT username FROM user_accounts WHERE role_code = ? AND active = 1 ORDER BY username",
                String.class, role).get(index);
    }

    /** Registers a shared office workstation (IT administrator) and returns its browser cookie. */
    protected Cookie registerWorkstation(String name, String assignedEmployeeId) throws Exception {
        Browser it = admin();
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("name", name);
        body.put("location", "Test office");
        body.put("assignedEmployeeId", assignedEmployeeId);
        body.put("bindThisBrowser", true);
        Res r = it.post("/api/workstations", body);
        if (r.status() != 200) throw new AssertionError("workstation registration failed: " + r.body());
        return r.cookie("WS_TOKEN");
    }

    /** An employee signed in on a registered workstation. */
    protected Browser employeeAtWorkstation(String employeeId) throws Exception {
        Browser b = login(user(employeeId));
        b.workstation = registerWorkstation("PC-" + employeeId + "-" + System.nanoTime() % 100000, null);
        return b;
    }
}
