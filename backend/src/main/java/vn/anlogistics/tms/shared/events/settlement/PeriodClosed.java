package vn.anlogistics.tms.shared.events.settlement;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Kỳ đối soát được chốt thành phiên bản bất biến {@code versionNo} (RPT-02, BR-24, Đ-43).
 * {@code order} và {@code dispatch} khoá sửa các đơn và chuyến thuộc kỳ này.
 */
public record PeriodClosed(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID periodId,
        int versionNo,
        List<UUID> orderIds,
        List<UUID> tripIds)
        implements DomainEvent {

    public PeriodClosed {
        orderIds = List.copyOf(orderIds);
        tripIds = List.copyOf(tripIds);
    }
}
