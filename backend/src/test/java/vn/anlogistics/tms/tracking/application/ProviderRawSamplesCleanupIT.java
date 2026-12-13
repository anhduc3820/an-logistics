package vn.anlogistics.tms.tracking.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;

/** P17-T01a: phản hồi gốc của nguồn thiết bị chỉ giữ 7 ngày (tab 6, Đ-09). */
class ProviderRawSamplesCleanupIT extends IntegrationTestBase {

    static final Instant NOW = Instant.parse("2026-12-13T20:00:00Z");

    @Autowired
    JdbcClient jdbc;

    @Test
    void P17_cleansProviderRawSamplesOlder7d() {
        jdbc.sql("delete from tracking.provider_raw_samples").update();
        insert(NOW.minusSeconds(7L * 86400 + 60));
        insert(NOW.minusSeconds(6L * 86400));

        new ProviderRawSamplesCleanupJob(jdbc, Clock.fixed(NOW, ZoneOffset.UTC)).cleanup();

        assertThat(jdbc.sql("select count(*) from tracking.provider_raw_samples")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    private void insert(Instant receivedAt) {
        jdbc.sql("insert into tracking.provider_raw_samples (received_at, payload) values (?, '{}'::jsonb)")
                .param(Timestamp.from(receivedAt))
                .update();
    }
}
