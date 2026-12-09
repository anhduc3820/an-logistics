package vn.anlogistics.tms.shared.events.dispatch;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Xe hỏng giữa đường: các việc chưa làm của {@code tripId} đã sang chuyến nháp {@code newTripId} (BR-26, Đ-04). Chuyến
 * cũ sang {@code TRANSFERRED}, rồi {@code COMPLETED} khi tài xế kết thúc phần đã làm.
 */
public record TripTransferred(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID tripId,
        String tripCode,
        UUID newTripId,
        String newTripCode,
        @Nullable UUID driverUserId)
        implements DomainEvent {}
