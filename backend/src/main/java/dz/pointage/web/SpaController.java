package dz.pointage.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the React application (built into /static) for every client-side route, so a page can be
 * reloaded or bookmarked. Only paths whose segments contain no dot are forwarded, and the first segment may not
 * be "api" or "assets": API calls and built files (/assets/index-xyz.js) must never receive index.html.
 */
@Controller
public class SpaController {
    @GetMapping({"/", "/{a:[^.]*}",
            "/{a:^(?!api$|assets$)[^.]*}/{b:[^.]*}",
            "/{a:^(?!api$|assets$)[^.]*}/{b:[^.]*}/{c:[^.]*}"})
    public String index(HttpServletRequest request) {
        return "forward:/index.html";
    }
}
