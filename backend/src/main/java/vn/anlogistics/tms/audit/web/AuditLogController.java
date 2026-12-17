package vn.anlogistics.tms.audit.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.audit.application.AuditEntry;
import vn.anlogistics.tms.audit.application.SearchAuditLogUseCase;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** {@code GET /api/v1/audit-log} (tab 4 § Nền tảng, PLT-04). Quyền kiểm ở use case. */
@RestController
@RequestMapping("/api/v1/audit-log")
class AuditLogController {

    private final SearchAuditLogUseCase search;

    AuditLogController(SearchAuditLogUseCase search) {
        this.search = search;
    }

    @GetMapping
    @UseCaseEndpoint(SearchAuditLogUseCase.class)
    PageResult<AuditEntry> search(
            @RequestParam(required = false) @Pattern(regexp = "[A-Za-z]{1,64}") @Nullable String entityType,
            @RequestParam(required = false) @Nullable UUID entityId,
            @RequestParam(required = false) @Nullable UUID actorUserId,
            @RequestParam(required = false) @Pattern(regexp = "[A-Z_]{1,64}") @Nullable String action,
            @RequestParam(required = false) @Nullable Instant from,
            @RequestParam(required = false) @Nullable Instant to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size,
            @RequestParam(defaultValue = "occurredAt,desc") @Pattern(regexp = "occurredAt,(asc|desc)") String sort) {
        return search.handle(new SearchAuditLogUseCase.Query(
                entityType, entityId, actorUserId, action, from, to, page, size, sort.endsWith(",asc")));
    }
}
