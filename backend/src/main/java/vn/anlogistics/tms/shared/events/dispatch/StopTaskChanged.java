package vn.anlogistics.tms.shared.events.dispatch;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Việc tại điểm được tạo, bỏ khỏi chuyến, chuyển chuyến, huỷ, kết thúc, hoặc chuyến của nó bắt đầu/bị huỷ (Đ-29). Chỉ
 * {@code dispatch} phát (P09/P10); {@code order} nghe để cập nhật {@code order_points.status} và tính lại trạng thái
 * đơn.
 *
 * @param taskStatus {@code PENDING, DONE, DONE_WITH_ISSUES, FAILED, CANCELLED, TRANSFERRED} (tab 2)
 * @param tripStatus trạng thái chuyến chứa việc ({@code DRAFT, DISPATCHED, ACCEPTED, IN_PROGRESS, ...}); {@code null}
 *     khi việc đã bỏ khỏi chuyến
 * @param failureParty bên gây ra khi tài xế ghi giao thất bại ({@code COMPANY, CUSTOMER, OTHER}); còn lại {@code null}
 */
public record StopTaskChanged(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID orderId,
        UUID orderPointId,
        UUID stopTaskId,
        @Nullable UUID tripId,
        String taskStatus,
        @Nullable String tripStatus,
        @Nullable String failureParty)
        implements DomainEvent {}
