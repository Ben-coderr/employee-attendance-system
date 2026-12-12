package dz.pointage.correction;

import dz.pointage.attendance.AttendanceRecordView;
import dz.pointage.common.ApiException;
import dz.pointage.common.PageResponse;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class CorrectionController {
    private final CorrectionService corrections;

    public CorrectionController(CorrectionService corrections) {
        this.corrections = corrections;
    }

    public record SubmitRequest(@NotNull LocalDate workDate, LocalDateTime requestedArrival,
                                LocalDateTime requestedDeparture, @NotBlank @Size(min = 10, max = 1000) String reason) {}

    public record DecisionRequest(boolean approve, @Size(max = 1000) String comment, LocalDateTime arrival,
                                  LocalDateTime departure, Boolean markAbsent, int version) {}

    public record CorrectRequest(LocalDateTime arrival, LocalDateTime departure,
                                 @NotBlank @Size(min = 5, max = 1000) String reason, int version) {}

    @PostMapping("/corrections")
    public CorrectionService.CorrectionRequestView submit(@Valid @RequestBody SubmitRequest body) {
        return corrections.submit(body.workDate(), body.requestedArrival(), body.requestedDeparture(), body.reason());
    }

    @GetMapping("/corrections/mine")
    public PageResponse<CorrectionService.CorrectionRequestView> mine(@RequestParam(required = false) String status,
                                                                      @RequestParam(required = false) Integer page,
                                                                      @RequestParam(required = false) Integer size) {
        return corrections.search(status, CurrentUser.employeeId(), null, null, PageResponse.clampPage(page),
                PageResponse.clampSize(size));
    }

    /** HR sees every request; a department manager sees the requests of their department (read only). */
    @GetMapping("/corrections")
    @PreAuthorize("hasAnyRole('HR_MANAGER','HR_ASSISTANT','DEPT_MANAGER')")
    public PageResponse<CorrectionService.CorrectionRequestView> search(@RequestParam(required = false) String status,
                                                                        @RequestParam(required = false) String employeeId,
                                                                        @RequestParam(required = false) String departmentId,
                                                                        @RequestParam(required = false) String q,
                                                                        @RequestParam(required = false) Integer page,
                                                                        @RequestParam(required = false) Integer size) {
        AppUserDetails u = CurrentUser.get();
        String dept = departmentId;
        if (u.departmentScope() != null) {
            if (dept != null && !dept.isBlank() && !dept.equals(u.departmentScope())) {
                throw ApiException.forbidden("OUT_OF_SCOPE", "You can only see your own department");
            }
            dept = u.departmentScope();
        }
        return corrections.search(status, employeeId, dept, q, PageResponse.clampPage(page), PageResponse.clampSize(size));
    }

    @GetMapping("/corrections/counts")
    @PreAuthorize("hasAnyRole('HR_MANAGER','HR_ASSISTANT')")
    public Map<String, Long> counts() {
        return corrections.counts();
    }

    @GetMapping("/corrections/{id}")
    public CorrectionService.CorrectionRequestView get(@PathVariable long id) {
        return corrections.getScoped(id);
    }

    @PostMapping("/corrections/{id}/cancel")
    public CorrectionService.CorrectionRequestView cancel(@PathVariable long id) {
        return corrections.cancel(id);
    }

    @PostMapping("/corrections/{id}/decision")
    @PreAuthorize("hasAnyRole('HR_MANAGER','HR_ASSISTANT')")
    public CorrectionService.CorrectionRequestView decide(@PathVariable long id, @Valid @RequestBody DecisionRequest body) {
        return corrections.decide(id, body.approve(), body.comment(), body.arrival(), body.departure(), body.markAbsent(),
                body.version());
    }

    /** Authorized direct correction of a record by HR (reason mandatory, history kept). */
    @PutMapping("/attendance/{id}/correction")
    @PreAuthorize("hasAnyRole('HR_MANAGER','HR_ASSISTANT')")
    public AttendanceRecordView correct(@PathVariable long id, @Valid @RequestBody CorrectRequest body) {
        return corrections.correct(id, body.arrival(), body.departure(), body.reason(), body.version());
    }
}
