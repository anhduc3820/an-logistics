package vn.anlogistics.tms.tracking.application;

import java.time.Clock;
import java.util.Comparator;
import java.util.Map;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.SseMessage;
import vn.anlogistics.tms.shared.SsePublisher;
import vn.anlogistics.tms.shared.events.execution.PhoneLocationsRecorded;
import vn.anlogistics.tms.shared.security.SystemOnly;
import vn.anlogistics.tms.tracking.infrastructure.TrackingConsentStore;
import vn.anlogistics.tms.tracking.infrastructure.TrackingLocationStore;
import vn.anlogistics.tms.tracking.infrastructure.TrackingLocationStore.PhonePoint;

/**
 * Ghi vị trí điện thoại vào {@code location_points} nguồn {@code PHONE} chỉ khi tài xế còn đồng ý (BR-28, Đ-24); điểm
 * mới nhất của xe cập nhật {@code vehicle_last_positions} và báo màn hình bản đồ qua SSE. Idempotent theo mã sự kiện.
 */
@Component
class PhoneLocationsListener {

    private static final String LISTENER_NAME = "tracking.phone-locations";
    static final String SOURCE = "PHONE";

    private final ProcessedEventRegistry processedEvents;
    private final TrackingConsentStore consent;
    private final TrackingLocationStore store;
    private final SsePublisher sse;
    private final Clock clock;

    PhoneLocationsListener(
            ProcessedEventRegistry processedEvents,
            TrackingConsentStore consent,
            TrackingLocationStore store,
            SsePublisher sse,
            Clock clock) {
        this.processedEvents = processedEvents;
        this.consent = consent;
        this.store = store;
        this.sse = sse;
        this.clock = clock;
    }

    @SystemOnly
    @ApplicationModuleListener
    void onPhoneLocationsRecorded(PhoneLocationsRecorded event) {
        if (!processedEvents.firstTime(LISTENER_NAME, event.eventId())) {
            return;
        }
        if (!consent.hasActiveConsent(event.companyId(), event.driverUserId())) {
            return; // BR-28: rút đồng ý thì bỏ điểm, không ghi
        }
        var receivedAt = clock.instant();
        var points = event.points().stream()
                .map(p -> new PhonePoint(p.recordedAt(), p.lat(), p.lon(), p.accuracyM()))
                .toList();
        points.forEach(p -> store.insertPhonePoint(
                event.companyId(), event.driverUserId(), event.vehicleId(), event.tripId(), p, receivedAt));
        if (event.vehicleId() == null) {
            return; // không có chuyến đang chạy: chỉ lưu điểm, không lên bản đồ đội xe
        }
        var newest = points.stream()
                .max(Comparator.comparing(PhonePoint::recordedAt))
                .orElseThrow();
        store.upsertLastPosition(event.companyId(), event.vehicleId(), SOURCE, newest);
        sse.publishAfterCommit(new SseMessage(
                event.companyId(),
                SseMessage.Type.POSITION,
                Map.of(
                        "vehicleId", event.vehicleId().toString(),
                        "source", SOURCE,
                        "recordedAt", newest.recordedAt().toString())));
    }
}
