package vn.anlogistics.tms.identity;

import java.util.Set;
import java.util.UUID;

/** Giao diện công khai duy nhất của phân hệ identity cho phân hệ khác (tab 1 § Cấu trúc bên trong một phân hệ). */
public interface IdentityApi {

    /**
     * Danh sách chi nhánh được gán cho người dùng; rỗng nghĩa là thấy mọi chi nhánh (Đ-13, dùng dựng
     * {@link vn.anlogistics.tms.shared.AccessScope}).
     */
    Set<UUID> branchIdsOf(UUID companyId, UUID userId);

    /** Tài xế có đồng ý xử lý dữ liệu vị trí còn hiệu lực với phiên bản chính sách hiện hành không (PLT-06, BR-28). */
    boolean hasActiveLocationConsent(UUID companyId, UUID userId);
}
