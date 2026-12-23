package vn.anlogistics.tms.shared.events.execution;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Sự kiện đã bàn giao được xử lý xong (Đ-62). Có thể tới trước {@link UndeliveredEventReceived}.
 *
 * @param resolution {@code ENTERED} (đã vào {@code driver_events}) hoặc {@code DISMISSED}
 * @param officeUserId người của văn phòng đã xử lý; {@code null} khi chính ứng dụng tài xế gửi lại được
 */
public record UndeliveredEventResolved(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID undeliveredEventId,
        String resolution,
        @Nullable String note,
        @Nullable UUID officeUserId)
        implements DomainEvent {}
