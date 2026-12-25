package vn.anlogistics.tms.execution.application;

import java.util.Set;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.domain.ShiftPolicy;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;

/** Xử lý sự kiện {@code SHIFT_ENDED}: đóng ca làm việc hiện tại của tài xế theo BR-27, giờ kết thúc là lúc bấm trên máy (Đ-73). */
@Component
class ShiftEndedEventHandler implements DriverEventHandler {

    private final ShiftStore shiftStore;
    private final ActiveTripChecker activeTripChecker;

    ShiftEndedEventHandler(ShiftStore shiftStore, ActiveTripChecker activeTripChecker) {
        this.shiftStore = shiftStore;
        this.activeTripChecker = activeTripChecker;
    }

    @Override
    public Set<String> supportedTypes() {
        return Set.of("SHIFT_ENDED");
    }

    @Override
    public DriverEventBatchEngine.HandlerDecision handle(DriverEventContext ctx) {
        var openShift = ctx.openShift();
        if (openShift.isEmpty()) {
            return DriverEventBatchEngine.HandlerDecision.applied();
        }
        boolean hasTripInProgress = activeTripChecker.hasTripInProgress(ctx.companyId(), ctx.driverUserId());
        if (!ShiftPolicy.canCloseManually(hasTripInProgress)) {
            return DriverEventBatchEngine.HandlerDecision.rejected("SHIFT_HAS_TRIP_IN_PROGRESS");
        }
        var shift = openShift.get();
        shiftStore.closeShift(
                shift.id(),
                ShiftPolicy.manualEnd(ctx.event().deviceTime(), ctx.serverTime(), shift.lastActivityAt()),
                ctx.serverTime(),
                "DRIVER",
                ctx.driverUserId());
        return DriverEventBatchEngine.HandlerDecision.applied();
    }
}
