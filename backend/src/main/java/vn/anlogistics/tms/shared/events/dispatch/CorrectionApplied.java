package vn.anlogistics.tms.shared.events.dispatch;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Lần sửa số liệu sau hoàn thành có hiệu lực (ngay dưới ngưỡng, hoặc sau khi Kế toán duyệt; BR-22, Đ-08).
 * {@code execution} tính lại dữ kiện phát sinh ({@code revision + 1}), {@code settlement} gắn cờ {@code edited}.
 */
public record CorrectionApplied(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID correctionId,
        UUID tripId,
        @Nullable UUID stopId,
        String field,
        @Nullable String oldValue,
        String newValue)
        implements DomainEvent {}
