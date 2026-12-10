package vn.anlogistics.tms.shared.events.execution;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Tài xế ghi ngoại lệ hoặc giao thất bại (BR-06, BR-13); {@code dispatch} tạo việc cần xử lý {@code STOP_ISSUE},
 * {@code notification} báo người xử lý.
 *
 * @param issueType loại ngoại lệ (Đ-12); {@code null} khi giao thất bại toàn bộ ({@code TASK_FAILED})
 */
public record StopIssueReported(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        @Nullable UUID driverUserId,
        UUID tripId,
        UUID stopId,
        UUID stopTaskId,
        UUID orderId,
        UUID sourceEventId,
        @Nullable String issueType,
        String reasonCode,
        List<Item> items)
        implements DomainEvent {

    public StopIssueReported {
        items = List.copyOf(items);
    }

    /** Số lượng theo dòng hàng; {@code dispatch} lấy phần chênh cho hàng còn trên xe (Đ-17). */
    public record Item(@Nullable UUID orderItemId, BigDecimal expectedQty, BigDecimal actualQty) {}
}
