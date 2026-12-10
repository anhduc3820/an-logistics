package vn.anlogistics.tms.shared.events.settlement;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Ban giám đốc duyệt mở lại kỳ đối soát (RPT-02, BR-25, Đ-43).
 * {@code order} và {@code dispatch} gỡ đúng {@code periodId} này khỏi danh sách khoá kỳ.
 */
public record PeriodReopened(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID periodId,
        UUID requestId,
        List<UUID> orderIds,
        List<UUID> tripIds)
        implements DomainEvent {

    public PeriodReopened {
        orderIds = List.copyOf(orderIds);
        tripIds = List.copyOf(tripIds);
    }
}
