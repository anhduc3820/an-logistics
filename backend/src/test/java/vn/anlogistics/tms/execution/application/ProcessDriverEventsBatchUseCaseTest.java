package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import vn.anlogistics.tms.execution.application.ProcessDriverEventsBatchUseCase.BatchCommand;
import vn.anlogistics.tms.execution.application.ProcessDriverEventsBatchUseCase.InvalidEvent;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.IncomingEvent;
import vn.anlogistics.tms.execution.domain.DriverEventBatchResult;
import vn.anlogistics.tms.execution.infrastructure.ConsentLookupStore;
import vn.anlogistics.tms.execution.infrastructure.DriverEventStore;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;

/** Lỗi của một sự kiện không làm hỏng cả lô (ENG-010, EP-003-T03). */
class ProcessDriverEventsBatchUseCaseTest {

    private static final UUID COMPANY = UUID.fromString("0193a6d0-0000-7000-8000-000000000001");
    private static final UUID DRIVER = UUID.fromString("0193a6d0-0000-7000-8000-000000000002");
    private static final Instant NOW = Instant.parse("2026-12-22T02:00:00Z");

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final Actor actor = mock(Actor.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final UndeliveredEventResolver undelivered = mock(UndeliveredEventResolver.class);
    private final List<IncomingEvent> handled = new ArrayList<>();
    private @Nullable RuntimeException failure;
    private ProcessDriverEventsBatchUseCase useCase;

    @BeforeEach
    void setUp() {
        var store = mock(DriverEventStore.class);
        when(store.insertIfAbsent(
                        any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(true);
        var shifts = mock(ShiftStore.class);
        when(shifts.findOpenShift(any(), any())).thenReturn(Optional.empty());
        when(settings.get(COMPANY, SettingKey.DRIVER_MIN_APP_VERSION)).thenReturn("1.0.0");
        when(settings.get(COMPANY, SettingKey.SYNC_CLOCK_SKEW_MIN)).thenReturn(30);
        when(transactions.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        when(actor.companyId()).thenReturn(COMPANY);
        when(actor.userId()).thenReturn(DRIVER);
        var handler = new DriverEventHandler() {
            @Override
            public Set<String> supportedTypes() {
                return Set.of("OK", "FAILS");
            }

            @Override
            public DriverEventBatchEngine.HandlerDecision handle(DriverEventContext ctx) {
                handled.add(ctx.event());
                if (failure != null && "FAILS".equals(ctx.event().type())) {
                    throw failure;
                }
                return DriverEventBatchEngine.HandlerDecision.applied();
            }
        };
        useCase = new ProcessDriverEventsBatchUseCase(
                store,
                shifts,
                mock(ConsentLookupStore.class),
                undelivered,
                settings,
                mock(ApplicationEventPublisher.class),
                meters,
                Clock.fixed(NOW, ZoneOffset.UTC),
                mock(IdGenerator.class),
                transactions,
                List.of(handler));
    }

    @Test
    void permanentErrorRefusesOnlyThatEventAndIsCountedSeparately() {
        failure = new IllegalStateException("bug");
        var events = fiveEventsThirdFails();

        var results =
                useCase.execute(command(events, List.of()), "1.0.0", actor).results();

        assertThat(results)
                .extracting(r -> r.result())
                .containsExactly(
                        DriverEventBatchResult.APPLIED,
                        DriverEventBatchResult.APPLIED,
                        DriverEventBatchResult.REJECTED,
                        DriverEventBatchResult.APPLIED,
                        DriverEventBatchResult.APPLIED);
        assertThat(results.get(2).reasonCode()).isEqualTo("INTERNAL_ERROR");
        verify(transactions, times(1)).rollback(any());
        assertThat(meters.counter(ProcessDriverEventsBatchUseCase.METRIC_INTERNAL_ERRORS)
                        .count())
                .isEqualTo(1);
        // cảnh báo ở alarms.tf đọc đúng nhãn này
        assertThat(meters.counter(ProcessDriverEventsBatchUseCase.METRIC_EVENTS_RECEIVED, "result", "REJECTED")
                        .count())
                .isEqualTo(1);
    }

    /** Đ-62: sự kiện đã bàn giao mà vẫn vào được thì văn phòng không còn gì để làm. */
    @Test
    void acceptedEventsResolveTheirHandoverAndRefusedOnesDoNot() {
        failure = new IllegalStateException("bug");
        var ok = event("OK", 0);
        var refused = event("FAILS", 1);
        var unknown = event("UNKNOWN_TYPE", 2);

        useCase.execute(command(List.of(ok, refused, unknown), List.of()), "1.0.0", actor);

        verify(undelivered).enteredByDriver(COMPANY, ok.eventId(), DRIVER, NOW);
        verifyNoMoreInteractions(undelivered);
    }

    @Test
    void temporaryErrorStopsTheBatchWith503() {
        failure = new CannotAcquireLockException("lock timeout");
        var events = fiveEventsThirdFails();

        assertThatThrownBy(() -> useCase.execute(command(events, List.of()), "1.0.0", actor))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));

        assertThat(handled).hasSize(3);
        verify(transactions, times(2)).commit(any());
        assertThat(meters.counter(ProcessDriverEventsBatchUseCase.METRIC_INTERNAL_ERRORS)
                        .count())
                .isZero();
    }

    /** EP-003-R04: hết kết nối khi đọc cấu hình, trước sự kiện đầu tiên. */
    @Test
    void temporaryErrorBeforeTheFirstEventAnswers503() {
        when(settings.get(COMPANY, SettingKey.SYNC_CLOCK_SKEW_MIN))
                .thenThrow(new CannotGetJdbcConnectionException("pool"));

        assertThatThrownBy(() -> useCase.execute(command(fiveEventsThirdFails(), List.of()), "1.0.0", actor))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));

        assertThat(handled).isEmpty();
    }

    @Test
    void otherErrorBeforeTheFirstEventIsNotHidden() {
        when(settings.get(COMPANY, SettingKey.SYNC_CLOCK_SKEW_MIN)).thenThrow(new IllegalStateException("bug"));

        assertThatThrownBy(() -> useCase.execute(command(fiveEventsThirdFails(), List.of()), "1.0.0", actor))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void invalidItemsAreRefusedAndCounted() {
        var bad = new InvalidEvent(UUID.randomUUID(), ErrorCode.MALFORMED_REQUEST);

        var results = useCase.execute(command(List.of(event("OK", 0)), List.of(bad)), "1.0.0", actor)
                .results();

        assertThat(results).hasSize(2);
        assertThat(results).anySatisfy(r -> {
            assertThat(r.eventId()).isEqualTo(bad.eventId());
            assertThat(r.result()).isEqualTo(DriverEventBatchResult.REJECTED);
            assertThat(r.reasonCode()).isEqualTo("MALFORMED_REQUEST");
        });
        assertThat(meters.counter(ProcessDriverEventsBatchUseCase.METRIC_EVENTS_RECEIVED, "result", "REJECTED")
                        .count())
                .isEqualTo(1);
    }

    @Test
    void invalidItemsCountTowardsTheBatchLimit() {
        var events = IntStream.range(0, DriverEventBatchEngine.MAX_BATCH_SIZE)
                .mapToObj(i -> event("OK", i))
                .toList();
        var bad = new InvalidEvent(UUID.randomUUID(), ErrorCode.VALIDATION_FAILED);

        assertThatThrownBy(() -> useCase.execute(command(events, List.of(bad)), "1.0.0", actor))
                .isInstanceOf(BusinessRuleViolation.class);
        verify(transactions, never()).getTransaction(any());
    }

    private static BatchCommand command(List<IncomingEvent> events, List<InvalidEvent> invalid) {
        return new BatchCommand(UUID.randomUUID(), events, invalid);
    }

    private static List<IncomingEvent> fiveEventsThirdFails() {
        return IntStream.range(0, 5)
                .mapToObj(i -> event(i == 2 ? "FAILS" : "OK", i))
                .toList();
    }

    private static IncomingEvent event(String type, int second) {
        return new IncomingEvent(
                UUID.randomUUID(), type, null, null, null, NOW.minusSeconds(60 - second), null, "1.0.0", Map.of());
    }
}
