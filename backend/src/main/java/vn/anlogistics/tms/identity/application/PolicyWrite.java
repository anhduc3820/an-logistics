package vn.anlogistics.tms.identity.application;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Phần chung của hai use case ghi chính sách: người gọi, kiểm lỗi và nhật ký {@code AUTHZ_POLICY_CHANGED} (Đ-23). */
@Component
class PolicyWrite {

    static final String ACTION = "AUTHZ_POLICY_CHANGED";

    private final CompanyContext context;
    private final ApplicationEventPublisher events;

    PolicyWrite(CompanyContext context, ApplicationEventPublisher events) {
        this.context = context;
        this.events = events;
    }

    /** Người đang đăng nhập (đã qua kiểm quyền, nên luôn có công ty và mã người dùng). */
    Caller caller() {
        var actor = context.currentActor().map(Actor::userId).orElseThrow();
        return new Caller(actor, context.requireCompanyId());
    }

    record Caller(UUID userId, UUID companyId) {}

    static void requireVersion(long actual, long expected) {
        if (actual != expected) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
    }

    /** Mã nào không có trong danh mục thì 422, không ghi gì. */
    static void requireKnown(Set<String> requested, Set<String> known, String field, String errorCode) {
        var unknown = requested.stream()
                .filter(code -> !known.contains(code))
                .sorted()
                .map(code -> new FieldViolation(field, errorCode, "Mã không tồn tại: " + code))
                .collect(Collectors.toList());
        if (!unknown.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, unknown);
        }
    }

    /** Ghi nhật ký trong cùng giao dịch (BR-30): giá trị trước và sau. */
    void audit(UUID companyId, String entityType, UUID entityId, String field, Set<String> before, Set<String> after) {
        events.publishEvent(new AuditRecord(
                companyId,
                ACTION,
                entityType,
                entityId,
                java.util.Map.of(field, before.stream().sorted().toList()),
                java.util.Map.of(field, after.stream().sorted().toList()),
                null,
                null));
    }
}
