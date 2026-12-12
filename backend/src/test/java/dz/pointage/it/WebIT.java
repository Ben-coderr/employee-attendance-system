package dz.pointage.it;

import dz.pointage.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The React build is served by the backend: page routes get index.html, built files get themselves. */
class WebIT extends IntegrationTest {

    @Test
    @DisplayName("WEB-01 Client-side routes (one or two levels) are forwarded to index.html")
    void routesForwarded() throws Exception {
        for (String route : new String[]{"/", "/me", "/my/requests", "/employees/E0001"}) {
            mvc.perform(get(route)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        }
    }

    @Test
    @DisplayName("WEB-02 Built JavaScript/CSS files are served as themselves, never as index.html")
    void assetsServed() throws Exception {
        ClassPathResource index = new ClassPathResource("static/index.html");
        if (!index.exists()) return; // frontend not built: nothing to check
        String html = index.getContentAsString(StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("/assets/[^\"]+\\.(js|css)").matcher(html);
        int checked = 0;
        while (m.find()) {
            var res = mvc.perform(get(m.group())).andExpect(status().isOk()).andReturn().getResponse();
            assertThat(res.getForwardedUrl()).isNull();
            assertThat(res.getContentType()).doesNotContain("html");
            checked++;
        }
        assertThat(checked).isGreaterThan(0);
        mvc.perform(get("/assets/does-not-exist.js")).andExpect(status().isNotFound());
    }
}
