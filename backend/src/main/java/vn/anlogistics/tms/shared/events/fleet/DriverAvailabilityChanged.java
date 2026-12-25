package vn.anlogistics.tms.shared.events.fleet;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Tài xế bị tạm ngưng, lưu trữ, hoặc làm việc trở lại; chỉ phát khi thật sự đổi (BR-08, Đ-74). */
public record DriverAvailabilityChanged(
        UUID eventId, Instant occurredAt, UUID companyId, UUID driverId, UUID driverUserId, boolean available)
        implements DomainEvent {}
