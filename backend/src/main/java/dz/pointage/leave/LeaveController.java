package dz.pointage.leave;

import dz.pointage.common.ApiException;
import dz.pointage.common.PageResponse;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/leave")
public class LeaveController {
    private final LeaveService leave;

    public LeaveController(LeaveService leave) {
        this.leave = leave;
    }

    public record SubmitRequest(@NotBlank String leaveType, @NotNull LocalDate startDate, @NotNull LocalDate endDate,
                                @Size(max = 1000) String reason) {}

    public record DecisionRequest(boolean approve, @Size(max = 1000) String comment, int version) {}

    @PostMapping
    public LeaveService.LeaveView submit(@Valid @RequestBody SubmitRequest body) {
        return leave.submit(body.leaveType(), body.startDate(), body.endDate(), body.reason());
    }

    @GetMapping("/mine")
    public PageResponse<LeaveService.LeaveView> mine(@RequestParam(required = false) String status,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer size) {
        return leave.search(status, CurrentUser.employeeId(), null, null, null, PageResponse.clampPage(page),
                PageResponse.clampSize(size));
    }

    /** HR and management see every request; a department manager sees their own department (read only). */
    @GetMapping
    @PreAuthorize("hasAnyRole('HR_MANAGER','HR_ASSISTANT','DEPT_MANAGER','MANAGEMENT')")
    public PageResponse<LeaveService.LeaveView> search(@RequestParam(required = false) String status,
                                                       @RequestParam(required = false) String employeeId,
                                                       @RequestParam(required = false) String departmentId,
                                                       @RequestParam(required = false) String q,
                                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate on,
                                                       @RequestParam(required = false) Integer page,
                                                       @RequestParam(required = false) Integer size) {
        return leave.search(status, employeeId, scope(departmentId), q, on, PageResponse.clampPage(page),
                PageResponse.clampSize(size));
    }

    @GetMapping("/counts")
    @PreAuthorize("hasAnyRole('HR_MANAGER','HR_ASSISTANT','DEPT_MANAGER','MANAGEMENT')")
    public Map<String, Long> counts() {
        return leave.counts(CurrentUser.get().departmentScope());
    }

    @GetMapping("/{id}")
    public LeaveService.LeaveView get(@PathVariable long id) {
        return leave.getScoped(id);
    }

    @PostMapping("/{id}/cancel")
    public LeaveService.LeaveView cancel(@PathVariable long id) {
        return leave.cancel(id);
    }

    @PostMapping("/{id}/decision")
    @PreAuthorize("hasAnyRole('HR_MANAGER','HR_ASSISTANT')")
    public LeaveService.LeaveView decide(@PathVariable long id, @Valid @RequestBody DecisionRequest body) {
        return leave.decide(id, body.approve(), body.comment(), body.version());
    }

    private static String scope(String departmentId) {
        AppUserDetails u = CurrentUser.get();
        if (u.departmentScope() == null) return departmentId;
        if (departmentId != null && !departmentId.isBlank() && !departmentId.equals(u.departmentScope())) {
            throw ApiException.forbidden("OUT_OF_SCOPE", "You can only see your own department");
        }
        return u.departmentScope();
    }
}
