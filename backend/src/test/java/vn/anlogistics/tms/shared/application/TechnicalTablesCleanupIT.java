package vn.anlogistics.tms.shared.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;

/** P17-T01a: việc dọn 03:00 các bảng kỹ thuật của {@code shared} (tab 3 § thời hạn lưu, Đ-09, Đ-31). */
class TechnicalTablesCleanupIT extends IntegrationTestBase {

    static final Instant NOW = Instant.parse("2026-12-13T20:00:00Z");

    @Autowired
    JdbcClient jdbc;

    private TechnicalTablesCleanupJob job;

    @BeforeEach
    void setUp() {
        job = new TechnicalTablesCleanupJob(jdbc, Clock.fixed(NOW, ZoneOffset.UTC), new SimpleMeterRegistry());
    }

    @Test
    void P17_cleansIdempotencyKeysOlderThan24h() {
        var old = UUID.randomUUID();
        var fresh = UUID.randomUUID();
        insertKey(old, NOW.minusSeconds(24 * 3600 + 60));
        insertKey(fresh, NOW.minusSeconds(23 * 3600));

        job.cleanup();

        assertThat(keyExists(old)).isFalse();
        assertThat(keyExists(fresh)).isTrue();
    }

    @Test
    void P17_cleansExportJobsOlder7d() {
        var old = UUID.randomUUID();
        var fresh = UUID.randomUUID();
        insertExport(old, NOW.minusSeconds(7 * 86400 + 60));
        insertExport(fresh, NOW.minusSeconds(6 * 86400));

        job.cleanup();

        assertThat(count("shared.export_jobs", old)).isZero();
        assertThat(count("shared.export_jobs", fresh)).isEqualTo(1);
    }

    @Test
    void P17_cleansCompletedEventPublicationOlder30d() {
        var oldDone = UUID.randomUUID();
        var oldPending = UUID.randomUUID();
        var freshDone = UUID.randomUUID();
        insertPublication(oldDone, NOW.minusSeconds(40 * 86400), NOW.minusSeconds(31 * 86400));
        insertPublication(oldPending, NOW.minusSeconds(40 * 86400), null);
        insertPublication(freshDone, NOW.minusSeconds(5 * 86400), NOW.minusSeconds(5 * 86400));

        job.cleanup();

        assertThat(count("shared.event_publication", oldDone)).isZero();
        assertThat(count("shared.event_publication", oldPending)).isEqualTo(1);
        assertThat(count("shared.event_publication", freshDone)).isEqualTo(1);
    }

    @Test
    void P17_cleansProcessedEventsOlder30d() {
        var old = UUID.randomUUID();
        var fresh = UUID.randomUUID();
        insertProcessed(old, NOW.minusSeconds(31 * 86400));
        insertProcessed(fresh, NOW.minusSeconds(29 * 86400));

        job.cleanup();

        assertThat(processedCount(old)).isZero();
        assertThat(processedCount(fresh)).isEqualTo(1);
    }

    @Test
    void P17_cleansRateLimitBuckets() {
        // Bucket4j không lưu thời điểm; mọi bộ đếm đầy lại sau ≤ 1 phút nên xoá hết lúc 03:00 là vô hại.
        jdbc.sql("insert into shared.rate_limit_buckets (id, state) values (987654321, null)")
                .update();

        job.cleanup();

        assertThat(jdbc.sql("select count(*) from shared.rate_limit_buckets where id = 987654321")
                        .query(Long.class)
                        .single())
                .isZero();
    }

    private void insertKey(UUID key, Instant createdAt) {
        jdbc.sql("""
                insert into shared.idempotency_keys
                  (user_id, key, company_id, request_method, request_path, request_hash, created_at)
                values (:u, :k, :c, 'POST', '/x', 'h', :t)""")
                .param("u", UUID.randomUUID())
                .param("k", key)
                .param("c", UUID.randomUUID())
                .param("t", java.sql.Timestamp.from(createdAt))
                .update();
    }

    private boolean keyExists(UUID key) {
        return jdbc.sql("select count(*) from shared.idempotency_keys where key = :k")
                        .param("k", key)
                        .query(Long.class)
                        .single()
                > 0;
    }

    private void insertExport(UUID id, Instant createdAt) {
        jdbc.sql("""
                insert into shared.export_jobs (id, company_id, created_at, kind, params)
                values (:id, :c, :t, 'ORDERS_XLSX', '{}'::jsonb)""")
                .param("id", id)
                .param("c", UUID.randomUUID())
                .param("t", java.sql.Timestamp.from(createdAt))
                .update();
    }

    private void insertPublication(UUID id, Instant published, Instant completed) {
        jdbc.sql("""
                insert into shared.event_publication
                  (id, listener_id, event_type, serialized_event, publication_date, completion_date)
                values (:id, 'l', 't', :s, :p, :c)""")
                .param("id", id)
                .param("s", id.toString())
                .param("p", java.sql.Timestamp.from(published))
                .param("c", completed == null ? null : java.sql.Timestamp.from(completed))
                .update();
    }

    private void insertProcessed(UUID eventId, Instant processedAt) {
        jdbc.sql("insert into shared.processed_events (listener, event_id, processed_at) values ('p17', :e, :t)")
                .param("e", eventId)
                .param("t", java.sql.Timestamp.from(processedAt))
                .update();
    }

    private long processedCount(UUID eventId) {
        return jdbc.sql("select count(*) from shared.processed_events where event_id = :e")
                .param("e", eventId)
                .query(Long.class)
                .single();
    }

    private long count(String table, UUID id) {
        return jdbc.sql("select count(*) from " + table + " where id = :id")
                .param("id", id)
                .query(Long.class)
                .single();
    }
}
