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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;
import vn.anlogistics.tms.shared.application.EventRepublisher;
import vn.anlogistics.tms.shared.application.ListFailedEventsUseCase;
import vn.anlogistics.tms.shared.application.ProcessedEvents;
import vn.anlogistics.tms.shared.application.ReplayFailedEventUseCase;
import vn.anlogistics.tms.shared.events.DomainEvent;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Sự kiện ghi vào shared.event_publication cùng giao dịch, phát sau commit; nơi nhận lỗi thì phát lại tối đa 10 lần;
 * nơi nhận idempotent theo eventId (tab 4 § Sự kiện nghiệp vụ, ADR-04, Đ-31).
 */
@Import(EventOutboxIT.Config.class)
class EventOutboxIT extends IntegrationTestBase {

    record OutboxProbe(UUID eventId, Instant occurredAt, UUID companyId, String mode) implements DomainEvent {}

    /**
     * Nơi nhận thử: "ok" luôn thành công, "flaky" lỗi lần đầu, "broken" luôn lỗi. Đọc số đếm qua phương thức: bean được
     * bọc proxy (nơi nhận bất đồng bộ), trường của proxy luôn rỗng.
     */
    static class ProbeListener {
        private final Map<UUID, AtomicInteger> handled = new ConcurrentHashMap<>();
        private final Map<UUID, AtomicInteger> attempts = new ConcurrentHashMap<>();
        private final ProcessedEvents processed;

        ProbeListener(ProcessedEvents processed) {
            this.processed = processed;
        }

        @ApplicationModuleListener
        @SystemOnly // đường thật: bất đồng bộ, không ai đăng nhập, chạy dưới Actor.system()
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

        public int attempts(UUID eventId) {
            var count = attempts.get(eventId);
            return count == null ? 0 : count.get();
        }

        public int handled(UUID eventId) {
            var count = handled.get(eventId);
            return count == null ? 0 : count.get();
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

    @Autowired
    PolicyReloader reloader;

    @Autowired
    ListFailedEventsUseCase listFailed;

    @Autowired
    ReplayFailedEventUseCase replay;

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
        return listener.handled(eventId);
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
        assertThat(listener.attempts(event.eventId())).isZero();
    }

    @Test
    void failedListenerRetriedThenProcessedOnce() {
        var event = probe("flaky");
        tx.executeWithoutResult(status -> events.publishEvent(event));
        await().atMost(Duration.ofSeconds(10))
                .until(() ->
                        listener.attempts(event.eventId()) == 1 && status(event).equals("FAILED"));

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

        await().atMost(Duration.ofSeconds(10)).until(() -> listener.attempts(event.eventId()) == 2);
        assertThat(handled(event.eventId())).isEqualTo(1);
    }

    /** Tab 4 § Sự kiện nghiệp vụ bước 4: sau lần chạy đầu còn được phát lại đủ 10 lần, rồi mới tính là hết lượt. */
    @Test
    void stopsAfterTenRetries() {
        jdbc.sql("delete from shared.event_publication").update(); // số đo đếm cả bảng
        var event = probe("broken");
        tx.executeWithoutResult(status -> events.publishEvent(event));

        for (int round = 0; round < 12; round++) {
            await().atMost(Duration.ofSeconds(10)).until(() -> status(event).equals("FAILED"));
            // đọc số lần đã chạy thay vì đếm vòng: việc nền @Scheduled thật có thể chạy xen vào
            int runs = listener.attempts(event.eventId());
            republisher.republish();
            // số đo lấy trước khi phát lại; còn lượt cuối (đã chạy 10 lần) thì chưa được tính là hết lượt
            assertThat(exhaustedGauge()).isEqualTo(runs > EventRepublisher.MAX_RETRIES ? 1 : 0);
        }
        await().atMost(Duration.ofSeconds(10)).until(() -> status(event).equals("FAILED"));

        assertThat(listener.attempts(event.eventId())).isEqualTo(1 + EventRepublisher.MAX_RETRIES);
        assertThat(exhaustedGauge()).isEqualTo(1);
    }

    /**
     * Tab 8 § Giám sát và cảnh báo: "Có bản ghi FAILED quá 10 phút". Tuổi tính từ lúc ghi sự kiện (nơi nhận chạy ngay
     * sau commit nên đó là lúc lỗi đầu); việc nền phát lại mỗi phút không được làm bản ghi "trẻ lại".
     */
    @Test
    void failedGaugeCountsRecordFirstFailedOverTenMinutesAgoDespiteRetries() {
        var event = failedProbePublished(Duration.ofMinutes(11));

        republisher.republish();

        assertThat(failedGauge()).isEqualTo(1);
        awaitRetried(event);
    }

    @Test
    void failedGaugeIgnoresRecordFailingForLessThanTenMinutes() {
        var event = failedProbePublished(Duration.ofMinutes(9));

        republisher.republish();

        awaitRetried(event); // chứng tỏ việc nền đã chạy thật (không bị ShedLock bỏ qua), số 0 không phải mặc định
        assertThat(failedGauge()).isZero();
    }

    /**
     * Tab 4 § Sự kiện nghiệp vụ bước 4: bản ghi đã hết lượt vẫn FAILED và nằm lại trong bảng, không được chiếm chỗ của
     * bản còn lượt. Modulith đọc một lô 100 bản FAILED cũ nhất rồi mới lọc số lượt.
     */
    @Test
    void exhaustedRecordsDoNotBlockRetryOfNewerFailedEvent() {
        jdbc.sql("delete from shared.event_publication").update();
        var event = probe("flaky");
        tx.executeWithoutResult(status -> events.publishEvent(event));
        await().atMost(Duration.ofSeconds(10))
                .until(() ->
                        listener.attempts(event.eventId()) == 1 && status(event).equals("FAILED"));
        insertOlderExhaustedCopies(event, 100);
        try {
            republisher.republish();

            await().atMost(Duration.ofSeconds(10)).until(() -> handled(event.eventId()) == 1);
            assertThat(exhaustedGauge()).isEqualTo(100);
        } finally {
            // không để lại 100 bản hết lượt cho kiểm thử khác dùng chung cơ sở dữ liệu
            jdbc.sql("delete from shared.event_publication").update();
        }
    }

    /**
     * TC-506-I1: hết lượt thì chỉ người có quyền phát lại được. Bản cần phát lại là bản mới nhất trong hơn 100 bản
     * FAILED: Modulith đọc lô cũ nhất trước rồi mới lọc.
     */
    @Test
    void replaysNewestExhaustedEventOnceItsCauseIsRemoved() {
        jdbc.sql("delete from shared.event_publication").update();
        var event = probe("flaky"); // lần chạy thứ hai thành công: nguyên nhân đã hết
        tx.executeWithoutResult(status -> events.publishEvent(event));
        await().atMost(Duration.ofSeconds(10))
                .until(() ->
                        listener.attempts(event.eventId()) == 1 && status(event).equals("FAILED"));
        insertOlderExhaustedCopies(event, 101);
        exhaust(event);
        var publicationId = publicationId(event);
        var companyId = companyId();
        try {
            TestAccounts.login(TestAccounts.create(jdbc, reloader, companyId, "DISPATCHER"), companyId, "DISPATCHER");
            assertThatThrownBy(() -> replay.handle(publicationId)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> listFailed.handle()).isInstanceOf(AccessDeniedException.class);

            TestAccounts.login(TestAccounts.create(jdbc, reloader, companyId, "ADMIN"), companyId, "ADMIN");
            var listed = listFailed.handle();
            assertThat(listed.total()).isEqualTo(102);
            assertThat(listed.items())
                    .filteredOn(e -> e.id().equals(publicationId))
                    .singleElement()
                    .satisfies(e -> {
                        assertThat(e.listener()).endsWith("ProbeListener.on");
                        assertThat(e.eventType()).endsWith("OutboxProbe");
                        assertThat(e.attempts()).isEqualTo(1 + EventRepublisher.MAX_RETRIES);
                        assertThat(e.replayable()).isTrue();
                    });

            replay.handle(publicationId);
            await().atMost(Duration.ofSeconds(10)).until(() -> handled(event.eventId()) == 1);
            await().atMost(Duration.ofSeconds(10)).until(() -> status(event).equals("COMPLETED"));

            assertThatThrownBy(() -> replay.handle(publicationId))
                    .isInstanceOfSatisfying(
                            BusinessRuleViolation.class,
                            e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
            assertThat(handled(event.eventId())).isEqualTo(1);
            assertThat(listFailed.handle().total()).isEqualTo(101);
            assertThat(jdbc.sql("""
                                    select count(*) from audit.audit_log
                                    where action = 'EVENT_REPLAYED' and entity_id = :id and company_id = :companyId""")
                            .param("id", publicationId)
                            .param("companyId", companyId)
                            .query(Long.class)
                            .single())
                    .isEqualTo(1);
        } finally {
            SecurityContextHolder.clearContext();
            jdbc.sql("delete from shared.event_publication").update();
        }
    }

    /** TC-506-I1: phát lại mà vẫn lỗi thì bản ghi về FAILED và phát lại được lần nữa; mỗi lần là một lượt. */
    @Test
    void replayThatFailsAgainStaysReplayable() {
        jdbc.sql("delete from shared.event_publication").update();
        var event = probe("broken");
        tx.executeWithoutResult(status -> events.publishEvent(event));
        await().atMost(Duration.ofSeconds(10))
                .until(() ->
                        listener.attempts(event.eventId()) == 1 && status(event).equals("FAILED"));
        exhaust(event);
        try {
            var companyId = companyId();
            TestAccounts.login(TestAccounts.create(jdbc, reloader, companyId, "ADMIN"), companyId, "ADMIN");
            for (int attempt = 2; attempt <= 3; attempt++) {
                int expected = attempt;
                replay.handle(publicationId(event));
                await().atMost(Duration.ofSeconds(10))
                        .until(() -> listener.attempts(event.eventId()) == expected
                                && status(event).equals("FAILED"));
            }
        } finally {
            SecurityContextHolder.clearContext();
            jdbc.sql("delete from shared.event_publication").update();
        }
    }

    private UUID companyId() {
        return jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
    }

    private void exhaust(OutboxProbe event) {
        jdbc.sql("""
                        update shared.event_publication set completion_attempts = :attempts
                        where serialized_event like :id""")
                .param("attempts", 1 + EventRepublisher.MAX_RETRIES)
                .param("id", "%" + event.eventId() + "%")
                .update();
    }

    private UUID publicationId(OutboxProbe event) {
        return jdbc.sql("select id from shared.event_publication where serialized_event like :id")
                .param("id", "%" + event.eventId() + "%")
                .query(UUID.class)
                .single();
    }

    /** Chép bản ghi của {@code event} thành {@code count} sự kiện khác, cũ hơn một ngày và đã hết lượt phát lại. */
    private void insertOlderExhaustedCopies(OutboxProbe event, int count) {
        jdbc.sql("""
                        insert into shared.event_publication (id, listener_id, event_type, serialized_event,
                            publication_date, status, completion_attempts, last_resubmission_date)
                        select gen_random_uuid(), listener_id, event_type,
                            replace(serialized_event, :eventId, gen_random_uuid()::text),
                            publication_date - interval '1 day', 'FAILED', :attempts, now() - interval '1 hour'
                        from shared.event_publication, generate_series(1, :count)
                        where serialized_event like :like""")
                .param("eventId", event.eventId().toString())
                .param("attempts", 1 + EventRepublisher.MAX_RETRIES)
                .param("count", count)
                .param("like", "%" + event.eventId() + "%")
                .update();
    }

    private void awaitRetried(OutboxProbe event) {
        await().atMost(Duration.ofSeconds(10))
                .until(() ->
                        listener.attempts(event.eventId()) == 2 && status(event).equals("FAILED"));
    }

    /**
     * Một bản ghi FAILED duy nhất trong bảng (số đo đếm cả bảng), ghi và lỗi lần đầu cách đây {@code age}, được phát
     * lại gần nhất một phút trước như nhịp của việc nền.
     */
    private OutboxProbe failedProbePublished(Duration age) {
        jdbc.sql("delete from shared.event_publication").update();
        var event = probe("broken");
        tx.executeWithoutResult(status -> events.publishEvent(event));
        await().atMost(Duration.ofSeconds(10))
                .until(() ->
                        listener.attempts(event.eventId()) == 1 && status(event).equals("FAILED"));
        jdbc.sql("""
                        update shared.event_publication
                        set publication_date = now() - make_interval(secs => :age),
                            last_resubmission_date = now() - interval '1 minute'
                        where serialized_event like :id""")
                .param("age", age.toSeconds())
                .param("id", "%" + event.eventId() + "%")
                .update();
        return event;
    }

    private double exhaustedGauge() {
        return meters.get("tms.events.exhausted").gauge().value();
    }

    private double failedGauge() {
        return meters.get("tms.events.failed").gauge().value();
    }

    private String status(OutboxProbe event) {
        return jdbc.sql("select coalesce(status, '') from shared.event_publication where serialized_event like :id")
                .param("id", "%" + event.eventId() + "%")
                .query(String.class)
                .optional()
                .orElse("");
    }
}
