package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.shared.application.EventRepublisher;
import vn.anlogistics.tms.shared.application.ProcessedEvents;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Sự kiện ghi vào shared.event_publication cùng giao dịch, phát sau commit; nơi nhận lỗi thì phát lại tối đa 10 lần;
 * nơi nhận idempotent theo eventId (tab 4 § Sự kiện nghiệp vụ, ADR-04, Đ-31).
 */
@Import(EventOutboxIT.Config.class)
class EventOutboxIT extends IntegrationTestBase {

    record OutboxProbe(UUID eventId, Instant occurredAt, UUID companyId, String mode) implements DomainEvent {}

    /** Nơi nhận thử: "ok" luôn thành công, "flaky" lỗi lần đầu, "broken" luôn lỗi. */
    static class ProbeListener {
        final Map<UUID, AtomicInteger> handled = new ConcurrentHashMap<>();
        final Map<UUID, AtomicInteger> attempts = new ConcurrentHashMap<>();
        final ProcessedEvents processed;

        ProbeListener(ProcessedEvents processed) {
            this.processed = processed;
        }

        @ApplicationModuleListener
        void on(OutboxProbe event) {
            int attempt = attempts.computeIfAbsent(event.eventId(), id -> new AtomicInteger())
                    .incrementAndGet();
            if ("broken".equals(event.mode()) || ("flaky".equals(event.mode()) && attempt == 1)) {
                throw new IllegalStateException("listener failure, attempt " + attempt);
            }
            if (processed.firstTime("EventOutboxIT.ProbeListener", event.eventId())) {
                handled.computeIfAbsent(event.eventId(), id -> new AtomicInteger())
                        .incrementAndGet();
            }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {
        @Bean
        ProbeListener probeListener(ProcessedEvents processed) {
            return new ProbeListener(processed);
        }
    }

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    ProbeListener listener;

    @Autowired
    EventRepublisher republisher;

    @Autowired
    MeterRegistry meters;

    private OutboxProbe probe(String mode) {
        return new OutboxProbe(UUID.randomUUID(), Instant.parse("2026-12-01T00:00:00Z"), UUID.randomUUID(), mode);
    }

    private long publicationRows(UUID eventId) {
        return jdbc.sql("select count(*) from shared.event_publication where serialized_event like :id")
                .param("id", "%" + eventId + "%")
                .query(Long.class)
                .single();
    }

    private int handled(UUID eventId) {
        return listener.handled.getOrDefault(eventId, new AtomicInteger()).get();
    }

    @Test
    void publishedInSameTransaction() {
        var event = probe("ok");
        tx.executeWithoutResult(status -> events.publishEvent(event));

        await().atMost(Duration.ofSeconds(10)).until(() -> handled(event.eventId()) == 1);
        assertThat(publicationRows(event.eventId())).isEqualTo(1);
    }

    @Test
    void rollbackDoesNotPublish() {
        var event = probe("ok");
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                    events.publishEvent(event);
                    throw new IllegalStateException("use case fails after publishing");
                }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(publicationRows(event.eventId())).isZero();
        assertThat(listener.attempts).doesNotContainKey(event.eventId());
    }

    @Test
    void failedListenerRetriedThenProcessedOnce() {
        var event = probe("flaky");
        tx.executeWithoutResult(status -> events.publishEvent(event));
        await().atMost(Duration.ofSeconds(10))
                .until(() -> listener.attempts.containsKey(event.eventId())
                        && status(event).equals("FAILED"));

        republisher.republish();

        await().atMost(Duration.ofSeconds(10)).until(() -> handled(event.eventId()) == 1);
        republisher.republish();
        assertThat(handled(event.eventId())).isEqualTo(1);
    }

    @Test
    void duplicateDeliveryOfSameEventIdIsHandledOnce() {
        var event = probe("ok");
        tx.executeWithoutResult(status -> events.publishEvent(event));
        tx.executeWithoutResult(status -> events.publishEvent(event));

        await().atMost(Duration.ofSeconds(10))
                .until(() -> listener.attempts.get(event.eventId()) != null
                        && listener.attempts.get(event.eventId()).get() == 2);
        assertThat(handled(event.eventId())).isEqualTo(1);
    }

    @Test
    void stopsAfterTenAttempts() {
        var event = probe("broken");
        tx.executeWithoutResult(status -> events.publishEvent(event));

        for (int round = 0; round < 12; round++) {
            await().atMost(Duration.ofSeconds(10)).until(() -> status(event).equals("FAILED"));
            republisher.republish();
        }
        await().atMost(Duration.ofSeconds(10)).until(() -> status(event).equals("FAILED"));

        assertThat(listener.attempts.get(event.eventId()).get()).isEqualTo(EventRepublisher.MAX_ATTEMPTS);
        assertThat(meters.get("tms.events.exhausted").gauge().value()).isGreaterThanOrEqualTo(1);
    }

    private String status(OutboxProbe event) {
        return jdbc.sql("select coalesce(status, '') from shared.event_publication where serialized_event like :id")
                .param("id", "%" + event.eventId() + "%")
                .query(String.class)
                .optional()
                .orElse("");
    }
}
