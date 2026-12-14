package vn.anlogistics.tms.tracking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;
import vn.anlogistics.tms.shared.events.tracking.TripDistanceMeasured;
import vn.anlogistics.tms.tracking.domain.VehiclePositionProvider;
import vn.anlogistics.tms.tracking.infrastructure.DeviceStore;
import vn.anlogistics.tms.tracking.infrastructure.TrackingLocationStore;

/** Tab 6: ưu tiên quãng đường nhà cung cấp đo được, không có thì tự tính từ điểm đã lưu. */
class TripCompletedListenerTest {

    private static final BigDecimal FROM_PROVIDER = new BigDecimal("42.500");
    private static final BigDecimal FROM_POINTS = new BigDecimal("40.000");

    private final UUID company = UUID.randomUUID();
    private final UUID vehicle = UUID.randomUUID();
    private Instant mappedFrom = Instant.EPOCH;

    @Test
    void usesTheProviderDistance() {
        var source = mock(VehiclePositionProvider.class);
        when(source.distanceKm(any(), any(), any())).thenReturn(Optional.of(FROM_PROVIDER));

        assertThat(measure(source)).isEqualTo(FROM_PROVIDER);
    }

    @Test
    void fallsBackToStoredPoints() {
        var empty = mock(VehiclePositionProvider.class);
        when(empty.distanceKm(any(), any(), any())).thenReturn(Optional.empty());
        var broken = mock(VehiclePositionProvider.class);
        when(broken.distanceKm(any(), any(), any())).thenThrow(new IllegalStateException("provider down"));

        assertThat(measure(empty)).isEqualTo(FROM_POINTS);
        assertThat(measure(broken)).isEqualTo(FROM_POINTS);
        assertThat(measure(null)).isEqualTo(FROM_POINTS);
    }

    @Test
    void aDeviceMappedAfterTheStartIsNotUsed() {
        var source = mock(VehiclePositionProvider.class);
        when(source.distanceKm(any(), any(), any())).thenReturn(Optional.of(FROM_PROVIDER));
        mappedFrom = Instant.parse("2026-12-14T02:00:00Z");

        assertThat(measure(source)).isEqualTo(FROM_POINTS);
    }

    private @Nullable BigDecimal measure(@Nullable VehiclePositionProvider source) {
        var processed = mock(ProcessedEventRegistry.class);
        when(processed.firstTime(any(), any())).thenReturn(true);
        var store = mock(TrackingLocationStore.class);
        when(store.deviceDistanceKm(any(), any(), any(), any())).thenReturn(Optional.of(FROM_POINTS));
        var devices = mock(DeviceStore.class);
        when(devices.activeMappings(company))
                .thenReturn(List.of(
                        new DeviceStore.Mapping(UUID.randomUUID(), company, "DEV-1", vehicle, "51C12345", mappedFrom)));
        @SuppressWarnings("unchecked")
        ObjectProvider<VehiclePositionProvider> providers = mock(ObjectProvider.class);
        when(providers.getIfAvailable()).thenReturn(source);
        var ids = mock(IdGenerator.class);
        when(ids.newId()).thenReturn(UUID.randomUUID());
        var events = mock(ApplicationEventPublisher.class);

        var completed = mock(TripCompleted.class);
        when(completed.eventId()).thenReturn(UUID.randomUUID());
        when(completed.companyId()).thenReturn(company);
        when(completed.tripId()).thenReturn(UUID.randomUUID());
        when(completed.vehicleId()).thenReturn(vehicle);
        when(completed.startedAt()).thenReturn(Instant.parse("2026-12-14T01:00:00Z"));
        when(completed.completedAt()).thenReturn(Instant.parse("2026-12-14T03:00:00Z"));
        when(completed.stops()).thenReturn(List.of());

        new TripCompletedListener(processed, store, devices, providers, ids, Clock.systemUTC(), events).on(completed);

        var published = ArgumentCaptor.forClass(TripDistanceMeasured.class);
        verify(events).publishEvent(published.capture());
        return published.getValue().totalKm();
    }
}
