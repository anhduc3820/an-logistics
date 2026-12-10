package vn.anlogistics.tms.execution.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.domain.EventLocation;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;

/**
 * Ngữ cảnh xử lý một sự kiện chuyến trong giao dịch riêng, của tài xế hoặc do điều phối nhập bù (BR-18).
 *
 * @param driverUserId tài xế của sự kiện; {@code null} khi nhập bù cho chuyến thuê ngoài
 * @param backfill {@code null} khi sự kiện do ứng dụng tài xế gửi
 */
public record DriverEventContext(
        UUID companyId,
        @Nullable UUID driverUserId,
        @Nullable UUID deviceId,
        Instant serverTime,
        Optional<ShiftStore.ShiftRow> openShift,
        boolean hasActiveConsent,
        DriverEventBatchEngine.IncomingEvent event,
        @Nullable EventLocation acceptedLocation,
        DispatchApi.Performer performer,
        @Nullable Backfill backfill) {

    /** @param documents ảnh chứng từ của lô, đã xác thực, mỗi sự kiện một ID bằng chứng riêng */
    record Backfill(boolean outsourced, List<ProofCollector.PendingProof> documents) {}

    /** Sự kiện do ứng dụng tài xế gửi. */
    public DriverEventContext(
            UUID companyId,
            UUID driverUserId,
            UUID deviceId,
            Instant serverTime,
            Optional<ShiftStore.ShiftRow> openShift,
            boolean hasActiveConsent,
            DriverEventBatchEngine.IncomingEvent event,
            @Nullable EventLocation acceptedLocation) {
        this(
                companyId,
                driverUserId,
                deviceId,
                serverTime,
                openShift,
                hasActiveConsent,
                event,
                acceptedLocation,
                new DispatchApi.Performer.Driver(driverUserId),
                null);
    }

    public boolean inActiveShift() {
        return openShift.isPresent();
    }
}
