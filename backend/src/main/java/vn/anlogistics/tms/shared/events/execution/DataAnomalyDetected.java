package vn.anlogistics.tms.shared.events.execution;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Sự kiện bất thường dữ liệu từ ứng dụng tài xế (BR-14, BR-17) để {@code dispatch} tạo việc cần xử lý
 * {@code DATA_ANOMALY}.
 */
public record DataAnomalyDetected(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID driverUserId,
        @Nullable UUID tripId,
        UUID sourceEventId,
        String anomalyCode,
        String detail)
        implements DomainEvent {}
