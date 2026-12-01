package vn.anlogistics.tms.shared;

import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Phạm vi dòng dữ liệu người gọi được thấy, áp vào SQL (không phải Casbin): công ty; phần đối soát của nhật ký (Đ-29).
 * Điều kiện chi nhánh và chuyến của chính tài xế (BR-19, Đ-27) thêm ở P04, P09 (tab 7 § Quyền).
 *
 * @param auditEntityTypes các {@code entity_type} của nhật ký được thấy; {@code null} là mọi loại
 */
public record AccessScope(UUID companyId, @Nullable Set<String> auditEntityTypes) {

    public AccessScope {
        auditEntityTypes = auditEntityTypes == null ? null : Set.copyOf(auditEntityTypes);
    }

    public static AccessScope company(UUID companyId) {
        return new AccessScope(companyId, null);
    }

    public static AccessScope auditLimitedTo(UUID companyId, Set<String> entityTypes) {
        if (entityTypes.isEmpty()) {
            throw new IllegalArgumentException("A limited audit scope needs at least one entity type");
        }
        return new AccessScope(companyId, entityTypes);
    }
}
