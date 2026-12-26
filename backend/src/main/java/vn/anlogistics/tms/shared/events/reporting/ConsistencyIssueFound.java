package vn.anlogistics.tms.shared.events.reporting;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Một bản ghi lệch giữa các phân hệ, phát lại mỗi đêm khi còn lệch (tab 3 § View kiểm tra nhất quán, Đ-74).
 *
 * @param check tên kiểm tra, ví dụ {@code lost_orders}
 * @param entityType {@code Order}, {@code Trip} hoặc {@code StopTask}
 */
public record ConsistencyIssueFound(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        String check,
        String entityType,
        UUID entityId,
        @Nullable UUID tripId,
        @Nullable UUID orderId)
        implements DomainEvent {}
