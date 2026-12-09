package vn.anlogistics.tms.tracking.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.SseMessage;
import vn.anlogistics.tms.shared.SsePublisher;
import vn.anlogistics.tms.shared.events.execution.PhoneLocationsRecorded;
import vn.anlogistics.tms.tracking.infrastructure.TrackingConsentStore;
import vn.anlogistics.tms.tracking.infrastructure.TrackingLocationStore;

/** BR-28: tracking chỉ ghi vị trí điện thoại khi tài xế còn đồng ý. */
class PhoneLocationsListenerTest {

    private final UUID company = UUID.randomUUID();
    private final UUID driver = UUID.randomUUID();
    private final UUID vehicle = UUID.randomUUID();
    private final ProcessedEventRegistry processed = mock(ProcessedEventRegistry.class);
    private final TrackingConsentStore consent = mock(TrackingConsentStore.class);
    private final TrackingLocationStore store = mock(TrackingLocationStore.class);
    private final SsePublisher sse = mock(SsePublisher.class);
    private final Instant now = Instant.parse("2026-12-09T03:00:00Z");
    private final PhoneLocationsListener listener =
            new PhoneLocationsListener(processed, consent, store, sse, Clock.fixed(now, ZoneOffset.UTC));

    private PhoneLocationsRecorded event(UUID vehicleId) {
        return new PhoneLocationsRecorded(
                1,
                UUID.randomUUID(),
                now,
                company,
                driver,
                UUID.randomUUID(),
                vehicleId,
                vehicleId == null ? null : UUID.randomUUID(),
                List.of(
                        new PhoneLocationsRecorded.Point(now.minusSeconds(60), 10.8, 106.7, 20),
                        new PhoneLocationsRecorded.Point(now.minusSeconds(10), 10.9, 106.8, 15)));
    }

    @Test
    void BR28_trackingStoresPhonePointsWhileConsented() {
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(consent.hasActiveConsent(company, driver)).thenReturn(true);

        listener.onPhoneLocationsRecorded(event(vehicle));

        verify(store, times(2)).insertPhonePoint(eq(company), eq(driver), eq(vehicle), any(), any(), eq(now));
        verify(store)
                .upsertLastPosition(
                        eq(company),
                        eq(vehicle),
                        eq("PHONE"),
                        eq(new TrackingLocationStore.PhonePoint(now.minusSeconds(10), 10.9, 106.8, 15)));
        verify(sse).publishAfterCommit(any(SseMessage.class));
    }

    @Test
    void BR28_trackingDropsPhonePointsAfterWithdraw() {
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(consent.hasActiveConsent(company, driver)).thenReturn(false);

        listener.onPhoneLocationsRecorded(event(vehicle));

        verify(store, never()).insertPhonePoint(any(), any(), any(), any(), any(), any());
        verify(store, never()).upsertLastPosition(any(), any(), any(), any());
        verify(sse, never()).publishAfterCommit(any());
    }

    @Test
    void duplicateEventIsIgnored() {
        when(processed.firstTime(any(), any())).thenReturn(false);

        listener.onPhoneLocationsRecorded(event(vehicle));

        verify(store, never()).insertPhonePoint(any(), any(), any(), any(), any(), any());
    }

    @Test
    void pointsWithoutActiveTripAreStoredButNotShownOnFleetMap() {
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(consent.hasActiveConsent(company, driver)).thenReturn(true);

        listener.onPhoneLocationsRecorded(event(null));

        verify(store, times(2)).insertPhonePoint(eq(company), eq(driver), eq(null), eq(null), any(), eq(now));
        verify(store, never()).upsertLastPosition(any(), any(), any(), any());
        verify(sse, never()).publishAfterCommit(any());
    }
}
