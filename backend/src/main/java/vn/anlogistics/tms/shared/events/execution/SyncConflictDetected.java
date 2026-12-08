package vn.anlogistics.tms.shared.events.execution;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Thao tác của tài xế xung đột với thay đổi của điều phối (BR-16); {@code dispatch} tạo việc cần xử lý
 * {@code SYNC_CONFLICT} (P10).
 */
public record SyncConflictDetected(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID driverUserId,
        @Nullable UUID tripId,
        UUID sourceEventId,
        String eventType)
        implements DomainEvent {}
