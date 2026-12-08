package vn.anlogistics.tms.shared.events.fleet;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Giấy tờ đã hết hạn (BR-21). {@code ownerLabel} là biển số; trống với tài xế để sự kiện không mang họ tên. */
public record DocumentExpired(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID documentId,
        String ownerType,
        UUID ownerId,
        @Nullable String ownerLabel,
        String docTypeName,
        LocalDate expiresOn,
        int daysLeft,
        @Nullable UUID driverUserId)
        implements DomainEvent {}
