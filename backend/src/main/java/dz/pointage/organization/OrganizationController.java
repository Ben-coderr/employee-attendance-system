package dz.pointage.organization;

import dz.pointage.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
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
public class OrganizationController {
    private final EmployeeService employees;
    private final OrganizationService org;

    public OrganizationController(EmployeeService employees, OrganizationService org) {
        this.employees = employees;
        this.org = org;
    }

    // ---- employees (scope checked in the service)

    @GetMapping("/employees")
    public PageResponse<EmployeeService.EmployeeView> employees(@RequestParam(required = false) String q,
                                                                @RequestParam(required = false) String departmentId,
                                                                @RequestParam(required = false) String status,
                                                                @RequestParam(required = false) String scheduleId,
                                                                @RequestParam(required = false) Integer page,
                                                                @RequestParam(required = false) Integer size) {
        return employees.search(q, departmentId, status, scheduleId, PageResponse.clampPage(page), PageResponse.clampSize(size));
    }

    @GetMapping("/employees/{id}")
    public Map<String, Object> employee(@PathVariable String id) {
        return employees.details(id);
    }

    @GetMapping("/employees/job-titles")
    public List<String> jobTitles() {
        return employees.jobTitles();
    }

    @PostMapping("/employees")
    @PreAuthorize("hasRole('HR_MANAGER')")
    public EmployeeService.EmployeeView create(@RequestBody EmployeeService.EmployeeInput in) {
        return employees.create(in);
    }

    @PutMapping("/employees/{id}")
    @PreAuthorize("hasRole('HR_MANAGER')")
    public EmployeeService.EmployeeView update(@PathVariable String id, @RequestBody EmployeeService.EmployeeInput in) {
        return employees.update(id, in);
    }

    @PostMapping("/employees/{id}/deactivate")
    @PreAuthorize("hasRole('HR_MANAGER')")
    public EmployeeService.EmployeeView deactivate(@PathVariable String id) {
        return employees.setActive(id, false);
    }

    @PostMapping("/employees/{id}/activate")
    @PreAuthorize("hasRole('HR_MANAGER')")
    public EmployeeService.EmployeeView activate(@PathVariable String id) {
        return employees.setActive(id, true);
    }

    // ---- departments

    public record DepartmentInput(String departmentId, String name, String managerEmployeeId) {}

    @GetMapping("/departments")
    public List<OrganizationService.DepartmentView> departments(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return org.departments(from, to);
    }

    @PostMapping("/departments")
    @PreAuthorize("hasRole('HR_MANAGER')")
    public Map<String, String> createDepartment(@RequestBody DepartmentInput in) {
        org.createDepartment(in.departmentId(), in.name(), in.managerEmployeeId());
        return Map.of("message", "Department created");
    }

    @PutMapping("/departments/{id}")
    @PreAuthorize("hasRole('HR_MANAGER')")
    public Map<String, String> updateDepartment(@PathVariable String id, @RequestBody DepartmentInput in) {
        org.updateDepartment(id, in.name(), in.managerEmployeeId());
        return Map.of("message", "Department updated");
    }

    // ---- work schedules (list visible to every signed-in user: employees see their own schedule)

    public record AssignRequest(@NotEmpty List<String> employeeIds) {}

    @GetMapping("/schedules")
    public List<OrganizationService.ScheduleView> schedules() {
        return org.schedules();
    }

    @PostMapping("/schedules")
    @PreAuthorize("hasRole('HR_MANAGER')")
    public Map<String, String> createSchedule(@RequestBody OrganizationService.ScheduleInput in) {
        org.saveSchedule(null, in, true);
        return Map.of("message", "Schedule created");
    }

    @PutMapping("/schedules/{id}")
    @PreAuthorize("hasRole('HR_MANAGER')")
    public Map<String, String> updateSchedule(@PathVariable String id, @RequestBody OrganizationService.ScheduleInput in) {
        org.saveSchedule(id, in, false);
        return Map.of("message", "Schedule updated");
    }

    @PostMapping("/schedules/{id}/assign")
    @PreAuthorize("hasRole('HR_MANAGER')")
    public Map<String, Object> assign(@PathVariable String id, @Valid @RequestBody AssignRequest body) {
        return Map.of("updated", org.assignSchedule(id, body.employeeIds()));
    }
}
