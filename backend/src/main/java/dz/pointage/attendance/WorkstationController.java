package dz.pointage.attendance;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Company workstations, managed by the IT administrator. */
@RestController
@RequestMapping("/api/workstations")
@PreAuthorize("hasRole('IT_ADMIN')")
public class WorkstationController {
    private final WorkstationService workstations;

    public WorkstationController(WorkstationService workstations) {
        this.workstations = workstations;
    }

    public record RegisterRequest(@NotBlank @Size(max = 60) String name, @Size(max = 120) String location,
                                  String assignedEmployeeId, boolean bindThisBrowser) {}

    public record UpdateRequest(@Size(max = 60) String name, @Size(max = 120) String location, String assignedEmployeeId,
                                Boolean active) {}

    @GetMapping
    public List<WorkstationService.Workstation> list() {
        return workstations.list();
    }

    @PostMapping
    public WorkstationService.Workstation register(@Valid @RequestBody RegisterRequest body, HttpServletRequest req,
                                                   HttpServletResponse res) {
        return workstations.register(body.name(), body.location(), body.assignedEmployeeId(), body.bindThisBrowser(), req, res);
    }

    @PostMapping("/{id}/bind-this-browser")
    public WorkstationService.Workstation bind(@PathVariable long id, HttpServletRequest req, HttpServletResponse res) {
        return workstations.bindThisBrowser(id, req, res);
    }

    @PutMapping("/{id}")
    public WorkstationService.Workstation update(@PathVariable long id, @Valid @RequestBody UpdateRequest body) {
        return workstations.update(id, body.name(), body.location(), body.assignedEmployeeId(), body.active());
    }
}
