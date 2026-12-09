package vn.anlogistics.tms.execution.application;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.domain.EventLocation;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.PhoneLocationsRecorded;

/**
 * Xử lý sự kiện {@code LOCATION_SAMPLES}: không lưu vào {@code driver_events}; nếu tài xế đang trong ca và có đồng ý
 * (BR-28) thì phát {@link PhoneLocationsRecorded} cho {@code tracking} (Đ-24).
 */
@Component
class LocationSamplesEventHandler implements DriverEventHandler {

    private static final int MAX_POINTS = 200;

    private final ApplicationEventPublisher eventPublisher;
    private final ShiftStore shiftStore;
    private final IdGenerator ids;
    private final DispatchApi dispatch;

    LocationSamplesEventHandler(
            ApplicationEventPublisher eventPublisher, ShiftStore shiftStore, IdGenerator ids, DispatchApi dispatch) {
        this.dispatch = dispatch;
        this.eventPublisher = eventPublisher;
        this.shiftStore = shiftStore;
        this.ids = ids;
    }

    @Override
    public Set<String> supportedTypes() {
        return Set.of("LOCATION_SAMPLES");
    }

    @Override
    public DriverEventBatchEngine.HandlerDecision handle(DriverEventContext ctx) {
        Object rawPoints = ctx.event().payload().get("points");
        if (!(rawPoints instanceof List<?> rawList) || rawList.isEmpty() || rawList.size() > MAX_POINTS) {
            return DriverEventBatchEngine.HandlerDecision.rejected("INVALID_LOCATION_SAMPLES");
        }

        List<PhoneLocationsRecorded.Point> parsedPoints = new ArrayList<>(rawList.size());
        for (Object item : rawList) {
            if (!(item instanceof Map<?, ?> map)) {
                return DriverEventBatchEngine.HandlerDecision.rejected("INVALID_LOCATION_SAMPLES");
            }
            Instant recordedAt = parseInstant(map.get("recordedAt"));
            Double lat = parseDouble(map.get("lat"));
            Double lon = parseDouble(map.get("lon"));
            Integer accuracyM = parseOptionalInteger(map.get("accuracyM"));
            if (recordedAt == null || lat == null || lon == null) {
                return DriverEventBatchEngine.HandlerDecision.rejected("INVALID_LOCATION_SAMPLES");
            }
            EventLocation candidate = new EventLocation(lat, lon, accuracyM);
            if (!candidate.isValid()) {
                return DriverEventBatchEngine.HandlerDecision.rejected("INVALID_LOCATION_SAMPLES");
            }
            parsedPoints.add(new PhoneLocationsRecorded.Point(recordedAt, lat, lon, accuracyM));
        }

        // BR-28: chỉ phát vị trí khi đang trong ca và có đồng ý; nếu không thì bỏ qua êm
        if (ctx.openShift().isPresent() && ctx.hasActiveConsent()) {
            var shift = ctx.openShift().get();
            var active = dispatch.activeVehicleOf(ctx.companyId(), ctx.driverUserId());
            eventPublisher.publishEvent(new PhoneLocationsRecorded(
                    PhoneLocationsRecorded.CURRENT_SCHEMA_VERSION,
                    ids.newId(),
                    ctx.serverTime(),
                    ctx.companyId(),
                    ctx.driverUserId(),
                    shift.id(),
                    active.map(DispatchApi.ActiveVehicle::vehicleId).orElse(null),
                    active.map(DispatchApi.ActiveVehicle::tripId).orElse(null),
                    parsedPoints));
            shiftStore.touchLastActivity(shift.id(), ctx.serverTime(), ctx.driverUserId());
        }

        return DriverEventBatchEngine.HandlerDecision.transientApplied(List.of());
    }

    private static @Nullable Instant parseInstant(@Nullable Object value) {
        if (!(value instanceof String str) || str.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(str);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static @Nullable Double parseDouble(@Nullable Object value) {
        if (value instanceof Number num) {
            return num.doubleValue();
        }
        return null;
    }

    private static @Nullable Integer parseOptionalInteger(@Nullable Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number num) {
            return num.intValue();
        }
        return -1;
    }
}
