package dz.pointage.audit;

import dz.pointage.common.PageResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit")
public class AuditController {
    private final AuditService audit;

    public AuditController(AuditService audit) {
        this.audit = audit;
    }

    /** IT sees everything; HR sees the trail too, to answer "who modified this record?". */
    @GetMapping
    @PreAuthorize("hasAnyRole('IT_ADMIN','HR_MANAGER','HR_ASSISTANT')")
    public PageResponse<AuditService.AuditEntry> search(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String entityId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return audit.search(from, to, action, actor, q, entityType, entityId,
                PageResponse.clampPage(page), PageResponse.clampSize(size));
    }

    @GetMapping("/actions")
    @PreAuthorize("hasAnyRole('IT_ADMIN','HR_MANAGER','HR_ASSISTANT')")
    public List<String> actions() {
        return audit.actions();
    }

    @GetMapping("/verify")
    @PreAuthorize("hasAnyRole('IT_ADMIN','HR_MANAGER')")
    public Map<String, Object> verify() {
        return audit.verifyChain();
    }
}
