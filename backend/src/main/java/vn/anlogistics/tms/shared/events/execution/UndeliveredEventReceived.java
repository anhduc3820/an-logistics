package vn.anlogistics.tms.shared.events.execution;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Điện thoại bàn giao một sự kiện không gửi vào được (Đ-62). Không mang nội dung sự kiện.
 *
 * @param undeliveredEventId mã sự kiện do điện thoại tạo, cũng là mã dòng {@code execution.undelivered_events}
 * @param driverUserId {@code null} khi điện thoại không rõ ai đã bấm
 * @param tripId chỉ có khi chuyến thuộc công ty
 * @param type loại do điện thoại gửi, có thể là loại hệ thống không biết
 * @param deviceTime lúc bấm theo giờ điện thoại; {@code null} khi không đọc được
 */
public record UndeliveredEventReceived(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID undeliveredEventId,
        @Nullable UUID driverUserId,
        @Nullable UUID tripId,
        @Nullable String type,
        @Nullable Instant deviceTime)
        implements DomainEvent {}
