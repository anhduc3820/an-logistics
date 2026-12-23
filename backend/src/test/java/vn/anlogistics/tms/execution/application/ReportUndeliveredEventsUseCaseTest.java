package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.infrastructure.DriverEventStore;
import vn.anlogistics.tms.execution.infrastructure.UndeliveredEventStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventReceived;

/** Nơi nhận sự kiện điện thoại không gửi được (EP-004-T02, Đ-62). */
class ReportUndeliveredEventsUseCaseTest {

    private static final UUID COMPANY = UUID.fromString("0193a6d0-0000-7000-8000-000000000001");
    private static final UUID DRIVER = UUID.fromString("0193a6d0-0000-7000-8000-000000000002");
    private static final UUID DEVICE = UUID.fromString("0193a6d0-0000-7000-8000-000000000003");
    private static final UUID TRIP = UUID.fromString("0193a6d0-0000-7000-8000-000000000004");
    private static final Instant NOW = Instant.parse("2026-12-23T02:00:00Z");

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final DriverEventStore driverEvents = mock(DriverEventStore.class);
    private final UndeliveredEventStore store = mock(UndeliveredEventStore.class);
    private final DispatchApi dispatch = mock(DispatchApi.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final Actor actor = mock(Actor.class);
    private final ReportUndeliveredEventsUseCase useCase = new ReportUndeliveredEventsUseCase(
            driverEvents,
            store,
            dispatch,
            JsonMapper.builder().build(),
            events,
            meters,
            Clock.fixed(NOW, ZoneOffset.UTC),
            ids,
            transactions);

    @BeforeEach
    void setUp() {
        when(transactions.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        when(actor.companyId()).thenReturn(COMPANY);
        when(actor.userId()).thenReturn(DRIVER);
        when(ids.newId()).thenAnswer(call -> UUID.randomUUID());
        when(store.insertIfAbsent(any())).thenReturn(true);
    }

    @Test
    void TC102U1_storesTheEventAndTellsTheOffice() {
        when(dispatch.tripCrew(COMPANY, TRIP)).thenReturn(Optional.of(new DispatchApi.TripCrew(false, null, DRIVER)));
        var item = item("TASK_COMPLETED", "PROOF_REQUIRED");
        item.put("tripId", TRIP.toString());

        var accepted = report(item);

        assertThat(accepted).containsExactly((String) item.get("eventId"));
        var row = storedRow();
        assertThat(row.companyId()).isEqualTo(COMPANY);
        assertThat(row.deviceId()).isEqualTo(DEVICE);
        assertThat(row.reportedBy()).isEqualTo(DRIVER);
        assertThat(row.driverUserId()).isEqualTo(DRIVER);
        assertThat(row.receivedAt()).isEqualTo(NOW);
        assertThat(row.payloadJson()).isEqualTo("{\"note\":\"x\"}");
        var published = published();
        assertThat(published.undeliveredEventId()).hasToString((String) item.get("eventId"));
        assertThat(published.tripId()).isEqualTo(TRIP);
        assertThat(published.type()).isEqualTo("TASK_COMPLETED");
        assertThat(published.deviceTime()).isEqualTo(Instant.parse("2026-12-23T01:00:00Z"));
    }

    @Test
    void TC102U1_ownerUnknownHasNoDriver() {
        report(item("STOP_ARRIVED", "OWNER_UNKNOWN"));

        assertThat(storedRow().driverUserId()).isNull();
        assertThat(storedRow().reportedBy()).isEqualTo(DRIVER);
        assertThat(published().driverUserId()).isNull();
    }

    @Test
    void BR19_unknownTripIsAcceptedButNotPassedOn() {
        when(dispatch.tripCrew(COMPANY, TRIP)).thenReturn(Optional.empty());
        var item = item("STOP_ARRIVED", "TRIP_NOT_ASSIGNED");
        item.put("tripId", TRIP.toString());

        assertThat(report(item)).hasSize(1);
        assertThat(published().tripId()).isNull();
    }

    @Test
    void TC102U1_payloadOver64KbIsReplacedByANote() {
        var item = item("TASK_COMPLETED", "PROOF_REQUIRED");
        item.put("payload", Map.of("note", "x".repeat(70_000)));

        assertThat(report(item)).hasSize(1);
        assertThat(storedRow().payloadJson()).isEqualTo("{\"payloadTooLarge\":true}");
    }

    @Test
    void repeatedHandoverIsConfirmedWithoutASecondMessage() {
        when(store.insertIfAbsent(any())).thenReturn(false);

        assertThat(report(item("STOP_ARRIVED", "X"))).hasSize(1);
        verifyNoInteractions(events);
    }

    /** Tài xế chụp lại ảnh sau khi đã báo: văn phòng phải thấy ảnh mới, không có việc thứ hai (EP-004-R02). */
    @Test
    void repeatedHandoverReplacesTheContentOfTheRow() {
        when(store.insertIfAbsent(any())).thenReturn(false);
        var item = item("TASK_COMPLETED", "PROOF_REQUIRED");
        item.put("payload", Map.of("photoKeys", List.of("new")));

        assertThat(report(item)).hasSize(1);

        var row = ArgumentCaptor.forClass(UndeliveredEventStore.NewRow.class);
        verify(store).replaceOpenContent(row.capture());
        assertThat(row.getValue().payloadJson()).isEqualTo("{\"photoKeys\":[\"new\"]}");
        assertThat(row.getValue().companyId()).isEqualTo(COMPANY);
        assertThat(row.getValue().reportedBy()).isEqualTo(DRIVER);
        verifyNoInteractions(events);
    }

    @Test
    void firstHandoverReplacesNothing() {
        report(item("STOP_ARRIVED", "X"));

        verify(store, never()).replaceOpenContent(any());
    }

    @Test
    void BR15_eventAlreadyStoredIsConfirmedWithoutARow() {
        when(driverEvents.existsById(any())).thenReturn(true);

        assertThat(report(item("STOP_ARRIVED", "X"))).hasSize(1);
        verify(store, never()).insertIfAbsent(any());
        verifyNoInteractions(events);
    }

    @Test
    void BR28_locationSamplesAreConfirmedAndOnlyCounted() {
        assertThat(report(item("LOCATION_SAMPLES", "INVALID_LOCATION_SAMPLES"))).hasSize(1);

        verifyNoInteractions(store, events);
        assertThat(meters.counter(
                                ReportUndeliveredEventsUseCase.METRIC_UNDELIVERED, "reason", "INVALID_LOCATION_SAMPLES")
                        .count())
                .isEqualTo(1);
    }

    @Test
    void oneFailingItemDoesNotRefuseTheOthers() {
        var bad = item("STOP_ARRIVED", "X");
        var good = item("STOP_DEPARTED", "X");
        when(store.insertIfAbsent(argThat(r -> r != null && r.event().sentId().equals(bad.get("eventId")))))
                .thenThrow(new IllegalStateException("bug"));

        assertThat(report(bad, good)).containsExactly((String) good.get("eventId"));
    }

    @Test
    void itemWithoutIdIsSkipped() {
        var good = item("STOP_DEPARTED", "X");

        assertThat(report(Map.of("type", "X"), good)).containsExactly((String) good.get("eventId"));
    }

    @Test
    void temporaryErrorAnswers503() {
        when(store.insertIfAbsent(any())).thenThrow(new CannotAcquireLockException("lock"));

        assertThatThrownBy(() -> report(item("STOP_ARRIVED", "X")))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
    }

    @Test
    void eleventhRequestOfADeviceInAMinuteIsRefused() {
        IntStream.range(0, 10).forEach(i -> report());

        assertThatThrownBy(this::report)
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, ex -> assertThat(ex.code()).isEqualTo(ErrorCode.RATE_LIMITED));
    }

    /** Mã lý do do điện thoại gửi: không để một ứng dụng lỗi sinh vô hạn chuỗi số đo. */
    @Test
    void reasonsOfTheMetricAreLimited() {
        for (int batch = 0; batch < 4; batch++) {
            int from = batch * 50;
            report(IntStream.range(from, from + 50)
                    .mapToObj(i -> item("STOP_ARRIVED", "REASON_" + i))
                    .toArray());
        }

        assertThat(meters.find(ReportUndeliveredEventsUseCase.METRIC_UNDELIVERED)
                        .counters())
                .hasSize(ReportUndeliveredEventsUseCase.MAX_METRIC_REASONS + 1);
        assertThat(meters.counter(ReportUndeliveredEventsUseCase.METRIC_UNDELIVERED, "reason", "OTHER")
                        .count())
                .isEqualTo(200 - ReportUndeliveredEventsUseCase.MAX_METRIC_REASONS);
    }

    private List<String> report(Object... items) {
        return useCase.execute(new ReportUndeliveredEventsUseCase.Command(DEVICE, List.of(items)), actor);
    }

    private UndeliveredEventStore.NewRow storedRow() {
        var row = ArgumentCaptor.forClass(UndeliveredEventStore.NewRow.class);
        verify(store).insertIfAbsent(row.capture());
        return row.getValue();
    }

    private UndeliveredEventReceived published() {
        var event = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(event.capture());
        return (UndeliveredEventReceived) event.getValue();
    }

    private static Map<String, Object> item(String type, String reason) {
        var item = new HashMap<String, Object>();
        item.put("eventId", UUID.randomUUID().toString());
        item.put("type", type);
        item.put("deviceTime", "2026-12-23T01:00:00Z");
        item.put("reasonCode", reason);
        item.put("payload", Map.of("note", "x"));
        return item;
    }
}
