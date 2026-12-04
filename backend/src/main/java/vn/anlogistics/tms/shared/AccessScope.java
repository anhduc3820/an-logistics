package vn.anlogistics.tms.shared;

import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Phạm vi dòng dữ liệu người gọi được thấy, áp vào SQL (không phải Casbin): công ty, chi nhánh (Đ-13), phần đối soát
 * của nhật ký (Đ-29). Điều kiện chuyến của chính tài xế (BR-19, Đ-27) thêm ở P09 (tab 7 § Quyền).
 *
 * @param companyId công ty hiện tại
 * @param auditEntityTypes các {@code entity_type} của nhật ký được thấy; {@code null} là mọi loại
 * @param branchIds các chi nhánh được gán trong {@code identity.user_branches}; {@code null} là thấy mọi chi nhánh
 */
public record AccessScope(
        UUID companyId,
        @Nullable Set<String> auditEntityTypes,
        @Nullable Set<UUID> branchIds) {

    public AccessScope {
        auditEntityTypes = auditEntityTypes == null ? null : Set.copyOf(auditEntityTypes);
        branchIds = branchIds == null || branchIds.isEmpty() ? null : Set.copyOf(branchIds);
    }

    public AccessScope(UUID companyId, @Nullable Set<String> auditEntityTypes) {
        this(companyId, auditEntityTypes, null);
    }

    public static AccessScope company(UUID companyId) {
        return new AccessScope(companyId, null, null);
    }

    public static AccessScope auditLimitedTo(UUID companyId, Set<String> entityTypes) {
        if (entityTypes.isEmpty()) {
            throw new IllegalArgumentException("A limited audit scope needs at least one entity type");
        }
        return new AccessScope(companyId, entityTypes, null);
    }

    /** Trả bản sao có gắn giới hạn chi nhánh; tập rỗng hoặc {@code null} nghĩa là thấy mọi chi nhánh (Đ-13). */
    public AccessScope withBranches(@Nullable Set<UUID> branches) {
        return new AccessScope(companyId, auditEntityTypes, branches);
    }

    public boolean isBranchRestricted() {
        return branchIds != null && !branchIds.isEmpty();
    }
}
