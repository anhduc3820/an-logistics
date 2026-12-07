package vn.anlogistics.tms.shared.events.dispatch;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Chuyến bị huỷ (nơi phát: P10). Chuyến chưa gán hoặc thuê ngoài không có tài xế. Mang {@code driverUserId} để {@code notification} đẩy tới tài xế (Đ-27, Đ-37). */
public record TripCancelled(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID tripId,
        String tripCode,
        @Nullable UUID driverUserId) implements DomainEvent {}
