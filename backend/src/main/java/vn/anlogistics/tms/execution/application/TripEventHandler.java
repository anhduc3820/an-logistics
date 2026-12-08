package vn.anlogistics.tms.execution.application;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverActionResult;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.HandlerDecision;
import vn.anlogistics.tms.settings.SettingsApi;

/**
 * Thao tác của tài xế trên chuyến: {@code TRIP_SEEN}, {@code TRIP_ACCEPTED}, {@code TRIP_REJECTED},
 * {@code CHANGE_ACKNOWLEDGED} (tab 5 § Loại sự kiện, BR-29). {@code REJECTED} chỉ dành cho gói sai hoặc chuyến không
 * thuộc người gửi; tới muộn so với thay đổi của điều phối thì là {@code CONFLICT} (BR-16).
 */
@Component
class TripEventHandler implements DriverEventHandler {

    private static final String REJECT_GROUP = "REJECT";

    private final DispatchApi dispatch;
    private final SettingsApi settings;

    TripEventHandler(DispatchApi dispatch, SettingsApi settings) {
        this.dispatch = dispatch;
        this.settings = settings;
    }

    @Override
    public Set<String> supportedTypes() {
        return Set.of("TRIP_SEEN", "TRIP_ACCEPTED", "TRIP_REJECTED", "CHANGE_ACKNOWLEDGED");
    }

    @Override
    public HandlerDecision handle(DriverEventContext ctx) {
        var event = ctx.event();
        UUID tripId = event.tripId();
        if (tripId == null) {
            return HandlerDecision.rejected("TRIP_ID_REQUIRED");
        }
        UUID companyId = ctx.companyId();
        UUID userId = ctx.driverUserId();
        Instant at = event.deviceTime();
        return switch (event.type()) {
            case "TRIP_SEEN" -> decide(dispatch.markSeen(companyId, userId, tripId, at));
            case "TRIP_ACCEPTED" -> decide(dispatch.accept(companyId, userId, tripId, at));
            case "TRIP_REJECTED" -> reject(ctx, tripId);
            default ->
                event.payload().get("tripVersion") instanceof Number
                        ? decide(dispatch.acknowledgeChange(companyId, userId, tripId))
                        : HandlerDecision.rejected("TRIP_VERSION_REQUIRED");
        };
    }

    private HandlerDecision reject(DriverEventContext ctx, UUID tripId) {
        String reasonCode = text(ctx, "reasonCode");
        if (reasonCode == null) {
            return HandlerDecision.rejected("REASON_REQUIRED");
        }
        var reason = settings.listActiveReasonCodes(ctx.companyId()).stream()
                .filter(r -> r.groupCode().equals(REJECT_GROUP) && r.code().equals(reasonCode))
                .findFirst();
        if (reason.isEmpty()) {
            return HandlerDecision.rejected("REASON_INVALID");
        }
        String note = text(ctx, "note");
        if (reason.get().requiresNote() && note == null) {
            return HandlerDecision.rejected("REASON_NOTE_REQUIRED");
        }
        return decide(dispatch.reject(
                ctx.companyId(),
                ctx.driverUserId(),
                tripId,
                reasonCode,
                note,
                ctx.event().deviceTime()));
    }

    private static HandlerDecision decide(DriverActionResult result) {
        return switch (result) {
            case APPLIED -> HandlerDecision.applied();
            case NOT_ASSIGNED -> HandlerDecision.rejected("TRIP_NOT_ASSIGNED");
            case CONFLICT -> HandlerDecision.conflict(List.of());
        };
    }

    private static @Nullable String text(DriverEventContext ctx, String key) {
        return ctx.event().payload().get(key) instanceof String value && !value.isBlank() ? value : null;
    }
}
