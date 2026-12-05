package vn.anlogistics.tms.execution.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.domain.EventLocation;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;

/** Ngữ cảnh xử lý một sự kiện tài xế trong giao dịch riêng. */
public record DriverEventContext(
        UUID companyId,
        UUID driverUserId,
        UUID deviceId,
        Instant serverTime,
        Optional<ShiftStore.ShiftRow> openShift,
        boolean hasActiveConsent,
        DriverEventBatchEngine.IncomingEvent event,
        @Nullable EventLocation acceptedLocation) {

    public boolean inActiveShift() {
        return openShift.isPresent();
    }
}
