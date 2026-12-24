package vn.anlogistics.tms.shared.events.execution;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Tài xế bấm SOS (DRV-08, Đ-19). Bỏ qua trường lạ: quay lui phiên bản thì SOS còn trong outbox vẫn phải đọc được.
 *
 * @param outsideShift máy chủ không có ca đang mở lúc nhận (Đ-60, DEC-03); trống ở sự kiện của phiên bản trước
 * @param pressedAt giờ bấm theo điện thoại; trống ở sự kiện của phiên bản trước
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SosRaised(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID driverUserId,
        @Nullable UUID tripId,
        UUID incidentId,
        UUID sourceEventId,
        @Nullable Boolean outsideShift,
        @Nullable Instant pressedAt)
        implements DomainEvent {}
