package vn.anlogistics.tms.reporting.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.transaction.PlatformTransactionManager;
import vn.anlogistics.tms.reporting.domain.ConsistencyCheck;
import vn.anlogistics.tms.reporting.infrastructure.ConsistencyQueries;
import vn.anlogistics.tms.shared.events.reporting.ConsistencyIssueFound;

/** ENG-111: số đo mỗi kiểm tra, và kiểm tra lỗi không được trông như "không có vi phạm". */
class ConsistencyCheckJobTest {

    private static final Instant NOW = Instant.parse("2026-12-24T21:30:00Z");

    private final ConsistencyQueries queries = mock(ConsistencyQueries.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final ConsistencyCheckJob job = new ConsistencyCheckJob(
            queries,
            Clock.fixed(NOW, ZoneOffset.UTC),
            meters,
            mock(PlatformTransactionManager.class),
            events,
            UUID::randomUUID);

    @Test
    void countsPerCheckAndIgnoresTheLastFifteenMinutes() {
        when(queries.find(eq(ConsistencyCheck.TRIP_KM), any(), any()))
                .thenReturn(List.of(violation(UUID.randomUUID()), violation(UUID.randomUUID())));

        assertThat(violations(ConsistencyCheck.TRIP_KM)).isNaN();
        job.check();

        assertThat(violations(ConsistencyCheck.TRIP_KM)).isEqualTo(2);
        assertThat(violations(ConsistencyCheck.LOST_ORDERS)).isZero();
        assertThat(runs()).isEqualTo(1);
        verify(queries)
                .find(
                        ConsistencyCheck.PENDING_TASKS,
                        NOW.minus(Duration.ofDays(60)),
                        NOW.minus(Duration.ofMinutes(15)));
    }

    @Test
    void failedCheckHasNoValueAndTheRunIsNotCounted() {
        when(queries.find(eq(ConsistencyCheck.PENDING_TASKS), any(), any()))
                .thenThrow(new QueryTimeoutException("statement timeout"));
        when(queries.find(eq(ConsistencyCheck.SHARED_RESOURCES), any(), any()))
                .thenReturn(List.of(violation(UUID.randomUUID())));

        job.check();

        assertThat(violations(ConsistencyCheck.PENDING_TASKS)).isNaN();
        assertThat(violations(ConsistencyCheck.SHARED_RESOURCES)).isEqualTo(1);
        assertThat(runs()).isZero();
    }

    /** ENG-112: đơn còn việc ở hai chuyến có hai dòng trong view nhưng chỉ báo một lần. */
    @Test
    void eachRecordIsReportedOncePerRun() {
        UUID order = UUID.randomUUID();
        var first = violation(order);
        when(queries.find(eq(ConsistencyCheck.CANCELLED_ORDERS), any(), any()))
                .thenReturn(List.of(first, violation(order)));

        job.check();

        var captor = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(captor.capture());
        var event = (ConsistencyIssueFound) captor.getValue();
        assertThat(event.check()).isEqualTo("cancelled_orders");
        assertThat(event.entityType()).isEqualTo("Order");
        assertThat(event.orderId()).isEqualTo(order);
        assertThat(event.tripId()).isEqualTo(first.relatedId());
        assertThat(violations(ConsistencyCheck.CANCELLED_ORDERS)).isEqualTo(2);
    }

    @Test
    void failedReportKeepsTheCountButTheRunIsNotCounted() {
        when(queries.find(eq(ConsistencyCheck.TRIP_KM), any(), any()))
                .thenReturn(List.of(violation(UUID.randomUUID())));
        doThrow(new IllegalStateException("outbox")).when(events).publishEvent(any(Object.class));

        job.check();

        assertThat(violations(ConsistencyCheck.TRIP_KM)).isEqualTo(1);
        assertThat(runs()).isZero();
    }

    private static ConsistencyQueries.Violation violation(UUID item) {
        return new ConsistencyQueries.Violation(UUID.randomUUID(), item, UUID.randomUUID());
    }

    private double violations(ConsistencyCheck check) {
        return meters.get("tms.consistency.violations")
                .tag("check", check.tag())
                .gauge()
                .value();
    }

    private double runs() {
        var counter = meters.find("tms.consistency.runs").counter();
        return counter == null ? 0 : counter.count();
    }
}
