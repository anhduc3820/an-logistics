package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.BillableFactsCalculator.Distance;
import vn.anlogistics.tms.execution.infrastructure.BillableFactStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.events.execution.BillableFactsRecorded;

/** TC-110-U1, ENG-110: một nơi tính dữ kiện, khoá chuyến trước khi đọc, revision luôn tăng (BR-14, BR-22, Đ-08). */
class BillableFactsRecorderTest {

    private static final Distance MEASURED =
            new Distance(new BigDecimal("98"), new BigDecimal("60"), new BigDecimal("38"));

    private final UUID companyId = UUID.randomUUID();
    private final UUID tripId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID stopId = UUID.randomUUID();
    private final DispatchApi dispatch = mock(DispatchApi.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final BillableFactStore store = mock(BillableFactStore.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final BillableFactsRecorder recorder = new BillableFactsRecorder(
            dispatch,
            settings,
            store,
            UUID::randomUUID,
            Clock.fixed(Instant.parse("2026-11-12T10:00:00Z"), ZoneOffset.UTC),
            publisher);

    @BeforeEach
    void settingsAndTrip() {
        when(settings.get(companyId, SettingKey.ODOMETER_DEVIATION_PCT)).thenReturn(15);
        when(settings.get(companyId, SettingKey.BUSINESS_DAY_CUTOFF_TIME)).thenReturn("04:00");
        when(dispatch.billableTrip(companyId, tripId)).thenReturn(Optional.of(trip(Map.of(), UUID.randomUUID())));
    }

    @Test
    void BR22_locksTheTripBeforeItReadsTheTripAndTheStoredFacts() {
        recorder.record(companyId, tripId, UUID.randomUUID(), MEASURED, false);

        var order = inOrder(store, dispatch);
        order.verify(store).lockTrip(companyId, tripId);
        order.verify(dispatch).billableTrip(companyId, tripId);
        order.verify(store).findByTrip(companyId, tripId);
    }

    @Test
    void BR14_firstDistanceGetsRevisionOneAndKeepsTheMeasuredDistance() {
        recorder.record(companyId, tripId, UUID.randomUUID(), MEASURED, false);

        var event = published();
        assertThat(event.revision()).isEqualTo(1);
        assertThat(event.facts())
                .filteredOn(f -> f.factType().endsWith("_KM"))
                .extracting(
                        BillableFactsRecorded.Fact::factType,
                        f -> f.valueNumeric().intValueExact())
                .containsExactly(tuple("TOTAL_KM", 100), tuple("LOADED_KM", 60), tuple("EMPTY_KM", 38));
        assertThat(event.facts()).allSatisfy(f -> assertThat(f.flags()).doesNotContain("edited"));
    }

    @Test
    void BR22_correctionKeepsTheStoredDistanceAndRaisesTheRevision() {
        when(store.findByTrip(companyId, tripId))
                .thenReturn(List.of(stored("LOADED_KM", "60", 4), stored("EMPTY_KM", "38", 4)));

        recorder.record(companyId, tripId, UUID.randomUUID(), null, true);

        var event = published();
        assertThat(event.revision()).isEqualTo(5);
        verify(store, times(event.facts().size())).upsert(any(), eq(5), any());
        assertThat(event.facts())
                .filteredOn(f -> f.factType().equals("LOADED_KM"))
                .singleElement()
                .satisfies(f -> assertThat(f.valueNumeric()).isEqualByComparingTo("60"));
        assertThat(event.facts()).allSatisfy(f -> assertThat(f.flags()).contains("edited"));
    }

    @Test
    void EP013V13_twoRedeliveredPointsAtOneStopAreBothRecorded() {
        UUID one = UUID.randomUUID();
        UUID two = UUID.randomUUID();
        when(dispatch.billableTrip(companyId, tripId))
                .thenReturn(Optional.of(trip(Map.of(one, "CUSTOMER", two, "COMPANY"), one, two)));

        recorder.record(companyId, tripId, UUID.randomUUID(), MEASURED, false);

        assertThat(published().facts())
                .filteredOn(f -> f.factType().equals("REDELIVERY_COUNT"))
                .hasSize(2);
    }

    @Test
    void tripWithoutBillableDataRecordsNothing() {
        when(dispatch.billableTrip(companyId, tripId)).thenReturn(Optional.empty());

        assertThat(recorder.record(companyId, tripId, UUID.randomUUID(), MEASURED, false))
                .isEmpty();

        verifyNoInteractions(publisher);
    }

    private BillableFactsRecorded published() {
        var captor = ArgumentCaptor.forClass(BillableFactsRecorded.class);
        verify(publisher).publishEvent(captor.capture());
        return captor.getValue();
    }

    private static BillableFactStore.StoredFact stored(String type, String value, int revision) {
        return new BillableFactStore.StoredFact(null, null, type, new BigDecimal(value), null, List.of(), revision);
    }

    private DispatchApi.BillableTrip trip(Map<UUID, String> redeliveries, UUID... points) {
        return new DispatchApi.BillableTrip(
                UUID.randomUUID(),
                new BigDecimal("1000"),
                new BigDecimal("1100"),
                null,
                Instant.parse("2026-11-12T06:00:00Z"),
                Instant.parse("2026-11-12T09:00:00Z"),
                List.of(new DispatchApi.BillableStop(
                        stopId,
                        Instant.parse("2026-11-12T07:00:00Z"),
                        Instant.parse("2026-11-12T07:20:00Z"),
                        "DRIVER",
                        List.of(points).stream()
                                .map(p -> new DispatchApi.BillableTask(
                                        orderId, p, Instant.parse("2026-11-12T07:50:00Z"), true))
                                .toList())),
                List.of(new DispatchApi.BillableOrder(
                        orderId, new BigDecimal("3000"), null, 100, null, false, false, redeliveries)));
    }
}
