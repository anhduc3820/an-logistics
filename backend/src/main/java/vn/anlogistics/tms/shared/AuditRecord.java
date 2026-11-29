package vn.anlogistics.tms.shared;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Một dòng nhật ký thao tác (BR-30). Use case phát bản ghi này <b>trong giao dịch của thay đổi</b>; phân hệ
 * {@code audit} nhận đồng bộ và ghi {@code audit.audit_log} cùng giao dịch, nên ghi nhật ký lỗi thì thay đổi bị huỷ
 * (báo cáo công nghệ § 5, tab 3 § Nhật ký thao tác). Người thực hiện, vai trò và mã truy vết lấy từ ngữ cảnh lúc ghi.
 *
 * @param companyId công ty của dữ liệu thay đổi (việc nền chạy dưới {@link Actor#system()} không có công ty)
 * @param action mã hành động UPPER_SNAKE, vd. {@code ORDER_CANCELLED}, {@code PERIOD_CLOSED}
 * @param entityType tên đối tượng theo thuật ngữ tab 2, vd. {@code Order}, {@code Trip}
 * @param before giá trị trước thay đổi, ghi dạng JSON; không có thì {@code null}
 * @param after giá trị sau thay đổi, ghi dạng JSON; không có thì {@code null}
 * @param reasonCode mã lý do trong danh mục lý do (Đ-12), nếu thao tác cần lý do
 */
public record AuditRecord(
        UUID companyId,
        String action,
        String entityType,
        @Nullable UUID entityId,
        @Nullable Object before,
        @Nullable Object after,
        @Nullable String reasonCode,
        @Nullable String reasonText) {

    public AuditRecord {
        Objects.requireNonNull(companyId, "companyId");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(entityType, "entityType");
    }
}
