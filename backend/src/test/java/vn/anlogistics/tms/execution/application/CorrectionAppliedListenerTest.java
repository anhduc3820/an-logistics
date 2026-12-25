package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.infrastructure.BillableFactStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.dispatch.CorrectionApplied;
import vn.anlogistics.tms.shared.events.execution.BillableFactsRecorded;

class CorrectionAppliedListenerTest {

    @Test
    void BR22_recalculatesBillableFactsWithIncrementedRevisionAndReplayDoesNotDoubleCount() {
        Set<String> seen = new HashSet<>();
        ProcessedEventRegistry registry = (name, id) -> seen.add(name + ":" + id);
        var dispatch = mock(DispatchApi.class);
        var settings = mock(SettingsApi.class);
        var store = mock(BillableFactStore.class);
        var publisher = mock(ApplicationEventPublisher.class);
        var clock = Clock.fixed(Instant.parse("2026-11-12T10:00:00Z"), ZoneOffset.UTC);

        UUID companyId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        UUID stopId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        when(settings.get(companyId, SettingKey.ODOMETER_DEVIATION_PCT)).thenReturn(15);
        when(settings.get(companyId, SettingKey.BUSINESS_DAY_CUTOFF_TIME)).thenReturn("04:00");
        when(store.findByTrip(companyId, tripId))
                .thenReturn(List.of(
                        new BillableFactStore.StoredFact(
                                null, null, "TOTAL_KM", new BigDecimal("100.0"), null, List.of(), 1),
                        new BillableFactStore.StoredFact(
                                null, null, "LOADED_KM", new BigDecimal("70.0"), null, List.of(), 1),
                        new BillableFactStore.StoredFact(
                                null, null, "EMPTY_KM", new BigDecimal("30.0"), null, List.of(), 1)));
        when(dispatch.billableTrip(companyId, tripId))
                .thenReturn(Optional.of(new DispatchApi.BillableTrip(
                        UUID.randomUUID(),
                        new BigDecimal("1000.0"),
                        new BigDecimal("1125.0"),
                        null,
                        Instant.parse("2026-11-12T06:00:00Z"),
                        Instant.parse("2026-11-12T09:00:00Z"),
                        List.of(new DispatchApi.BillableStop(
                                stopId,
                                Instant.parse("2026-11-12T07:00:00Z"),
                                Instant.parse("2026-11-12T07:20:00Z"),
                                "DRIVER",
                                List.of(new DispatchApi.BillableTask(
                                        orderId, UUID.randomUUID(), Instant.parse("2026-11-12T07:50:00Z"), true)))),
                        List.of(new DispatchApi.BillableOrder(
                                orderId, new BigDecimal("3000"), null, 100, null, false, false, java.util.Map.of())))));

        var listener = new CorrectionAppliedListener(
                registry, new BillableFactsRecorder(dispatch, settings, store, UUID::randomUUID, clock, publisher));
        var event = new CorrectionApplied(
                UUID.randomUUID(),
                Instant.parse("2026-11-12T09:59:00Z"),
                companyId,
                UUID.randomUUID(),
                tripId,
                null,
                "ODOMETER_END",
                "1100.0",
                "1125.0");

        listener.on(event);
        // Phát lại cùng eventId bị bỏ qua
        listener.on(event);

        var captor = ArgumentCaptor.forClass(BillableFactsRecorded.class);
        verify(publisher, times(1)).publishEvent(captor.capture());
        verify(store, times(captor.getValue().facts().size())).upsert(any(), eq(2), any());
        // Các dòng khác cũng được upsert với revision = 2
        assertThat(captor.getValue().revision()).isEqualTo(2);
        var totalFact = captor.getValue().facts().stream()
                .filter(f -> "TOTAL_KM".equals(f.factType()))
                .findFirst()
                .orElseThrow();
        assertThat(totalFact.valueNumeric()).isEqualByComparingTo("125.0");
        assertThat(totalFact.flags()).contains("edited", "odometer_anomaly");
    }
}
