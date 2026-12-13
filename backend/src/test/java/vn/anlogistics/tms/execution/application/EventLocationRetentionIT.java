package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.settings.SettingsApi;

/** P17-T01b: phân vùng {@code event_locations} quá {@code retention.photo_months} bị xoá, phân vùng còn hạn giữ (Đ-29). */
class EventLocationRetentionIT extends IntegrationTestBase {

    static final Instant NOW = Instant.parse("2026-12-13T20:00:00Z");

    @Autowired
    JdbcClient jdbc;

    @Autowired
    SettingsApi settings;

    @Test
    void P17_dropsEventLocationPartitionsOlderThanPhotoRetention() {
        var owner = JdbcClient.create(new DriverManagerDataSource(POSTGIS.getJdbcUrl(), "tms_owner", "owner"));
        // 24 tháng: hạn cắt là 01/12/2024; 2023-01 quá hạn, 2025-01 còn hạn
        for (String[] p :
                new String[][] {{"2023m01", "2023-01-01", "2023-02-01"}, {"2025m01", "2025-01-01", "2025-02-01"}}) {
            owner.sql("drop table if exists execution.event_locations_y" + p[0]).update();
            owner.sql("create table execution.event_locations_y" + p[0]
                            + " partition of execution.event_locations for values from ('" + p[1] + "') to ('"
                            + p[2] + "')")
                    .update();
        }

        new EventLocationRetentionJob(jdbc, settings, Clock.fixed(NOW, ZoneOffset.UTC), new SimpleMeterRegistry())
                .cleanup();

        assertThat(exists("event_locations_y2023m01")).isFalse();
        assertThat(exists("event_locations_y2025m01")).isTrue();
    }

    private boolean exists(String table) {
        return jdbc.sql("select to_regclass('execution." + table + "') is not null")
                .query(Boolean.class)
                .single();
    }
}
