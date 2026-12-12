package dz.pointage.attendance;

import dz.pointage.common.PageResponse;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AttendanceController {
    private final AttendanceService attendance;
    private final AttendanceQueryService query;
    private final WorkstationService workstations;

    public AttendanceController(AttendanceService attendance, AttendanceQueryService query, WorkstationService workstations) {
        this.attendance = attendance;
        this.query = query;
        this.workstations = workstations;
    }

    @PostMapping("/attendance/check-in")
    public AttendanceService.CheckResult checkIn(HttpServletRequest req) {
        return attendance.checkIn(req);
    }

    @PostMapping("/attendance/check-out")
    public AttendanceService.CheckResult checkOut(HttpServletRequest req) {
        return attendance.checkOut(req);
    }

    /** Can this browser be used to check in? (shown on the employee dashboard) */
    @GetMapping("/attendance/workstation-status")
    public WorkstationService.BrowserStatus workstationStatus(HttpServletRequest req) {
        return workstations.browserStatus(req, CurrentUser.get().employeeId());
    }

    /** Search, automatically limited to what the caller may see. */
    @GetMapping("/attendance")
    public PageResponse<AttendanceRecordView> search(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String employeeId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        AppUserDetails user = CurrentUser.get();
        var filter = query.scoped(user, new AttendanceQueryService.Filter(from, to, departmentId, employeeId, status, q,
                sort, direction));
        return query.search(filter, PageResponse.clampPage(page), PageResponse.clampSize(size));
    }

    /** One record with its full correction history (who changed what, when and why). */
    @GetMapping("/attendance/{id}")
    public Map<String, Object> get(@PathVariable long id) {
        AttendanceRecordView r = query.getScoped(CurrentUser.get(), id);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("record", r);
        m.put("corrections", query.corrections(id));
        return m;
    }
}
