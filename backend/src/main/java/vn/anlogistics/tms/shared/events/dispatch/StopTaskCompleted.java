package vn.anlogistics.tms.shared.events.dispatch;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.CarriedStateEvent;

/**
 * Một việc tại điểm dừng kết thúc ({@code DONE}, {@code DONE_WITH_ISSUES}, {@code FAILED}; tab 4 § Sự kiện nghiệp vụ,
 * Đ-07, Đ-08, Đ-24). Mang đủ dữ liệu để {@code documents} cập nhật chứng từ gốc (BR-20) và {@code settlement} dựng dòng
 * bảng kê mà không gọi ngược {@code dispatch} hay {@code execution}.
 */
public record StopTaskCompleted(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        int schemaVersion,
        UUID tripId,
        UUID stopId,
        UUID stopTaskId,
        UUID orderId,
        UUID orderPointId,
        @Nullable UUID driverId,
        String status,
        @Nullable Instant arrivedAt,
        @Nullable Instant workStartedAt,
        Instant completedAt,
        @Nullable Instant departedAt,
        @Nullable String recipientName,
        List<ProofItem> proofs,
        boolean paperworkCollected,
        boolean backfilled,
        @Nullable Integer palletsDelivered,
        @Nullable Integer palletsReturned)
        implements CarriedStateEvent {

    public static final int SCHEMA_VERSION = 1;

    public StopTaskCompleted {
        proofs = List.copyOf(proofs);
    }

    public record ProofItem(UUID proofId, String kind, String s3Key) {}
}
