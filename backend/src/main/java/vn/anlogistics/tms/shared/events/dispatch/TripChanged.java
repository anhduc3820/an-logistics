package vn.anlogistics.tms.shared.events.dispatch;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Nội dung chuyến đang ở chỗ tài xế đổi. Mang {@code driverUserId} để {@code notification} đẩy tới tài xế (Đ-27, Đ-37). */
public record TripChanged(
        UUID eventId, Instant occurredAt, UUID companyId, UUID tripId, String tripCode, UUID driverUserId)
        implements DomainEvent {}
