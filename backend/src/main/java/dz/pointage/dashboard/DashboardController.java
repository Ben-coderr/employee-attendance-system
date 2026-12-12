package dz.pointage.dashboard;

import dz.pointage.report.ReportService;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final DashboardService dashboard;
    private final ReportService reports;

    public DashboardController(DashboardService dashboard, ReportService reports) {
        this.dashboard = dashboard;
        this.reports = reports;
    }

    /** HR, management (all departments) or a department manager (own department). Others: 403. */
    @GetMapping("/overview")
    public Map<String, Object> overview(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                        @RequestParam(required = false) String departmentId) {
        AppUserDetails u = CurrentUser.get();
        return dashboard.overview(date, reports.scope(u, departmentId));
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest req) {
        return dashboard.me(CurrentUser.employeeId(), req);
    }
}
