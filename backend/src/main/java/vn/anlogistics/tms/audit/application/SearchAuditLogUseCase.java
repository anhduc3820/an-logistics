package vn.anlogistics.tms.audit.application;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.audit.infrastructure.AuditLogQuery;
import vn.anlogistics.tms.shared.AccessScope;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.PermissionChecker;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * PLT-04: tra cứu nhật ký theo đối tượng, người, thời gian. {@code audit.read} thấy mọi dòng của công ty; chỉ có
 * {@code audit.read.settlement} thì chỉ thấy phần đối soát (tab 7 § Quyền, Đ-11).
 */
@Component
public class SearchAuditLogUseCase {

    /** Phạm vi của {@code audit.read.settlement} (tab 7, Đ-11). */
    static final Set<String> SETTLEMENT_ENTITY_TYPES = Set.of(
            "SettlementPeriod", "StatementLine", "StatementVersion", "PeriodReopenRequest", "Correction", "Paperwork");

    private static final Instant EARLIEST = Instant.parse("0001-01-01T00:00:00Z");
    private static final Instant LATEST = Instant.parse("9999-12-31T23:59:59Z");

    /**
     * @param from từ thời điểm này (gồm cả)
     * @param to tới trước thời điểm này (không gồm)
     */
    public record Query(
            @Nullable String entityType,
            @Nullable UUID entityId,
            @Nullable UUID actorUserId,
            @Nullable String action,
            @Nullable Instant from,
            @Nullable Instant to,
            int page,
            int size,
            boolean ascending) {}

    private final CompanyContext context;
    private final PermissionChecker permissions;
    private final AuditLogQuery log;

    SearchAuditLogUseCase(CompanyContext context, PermissionChecker permissions, AuditLogQuery log) {
        this.context = context;
        this.permissions = permissions;
        this.log = log;
    }

    @RequiresPermission(anyOf = {Permission.AUDIT_READ, Permission.AUDIT_READ_SETTLEMENT})
    @Transactional(readOnly = true)
    public PageResult<AuditEntry> handle(Query query) {
        var from = query.from();
        var to = query.to();
        requireValidRange(from, to);
        var actor = context.currentActor().orElseThrow();
        var companyId = context.requireCompanyId();
        var scope = permissions.isAllowed(actor, Permission.AUDIT_READ)
                ? AccessScope.company(companyId)
                : AccessScope.auditLimitedTo(companyId, SETTLEMENT_ENTITY_TYPES);
        return log.search(
                scope,
                new AuditLogQuery.Filter(
                        query.entityType(), query.entityId(), query.actorUserId(), query.action(), from, to),
                query.page(),
                query.size(),
                query.ascending());
    }

    /** Thời điểm ngoài năm 1…9999 làm PostgreSQL ném lỗi (500): báo 422 từ trước. */
    static void requireValidRange(@Nullable Instant from, @Nullable Instant to) {
        requireSupported("from", from);
        requireSupported("to", to);
        if (from != null && to != null && !from.isBefore(to)) {
            throw invalid("to", "INVALID_RANGE", "Thời điểm to phải sau from");
        }
    }

    private static void requireSupported(String field, @Nullable Instant time) {
        if (time != null && (time.isBefore(EARLIEST) || time.isAfter(LATEST))) {
            throw invalid(field, "OUT_OF_RANGE", "Thời điểm phải trong khoảng năm 1 đến năm 9999");
        }
    }

    private static BusinessRuleViolation invalid(String field, String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation(field, code, message)));
    }
}
