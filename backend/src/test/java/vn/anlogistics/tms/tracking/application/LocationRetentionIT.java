package vn.anlogistics.tms.tracking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;

/** P17-T01b: xoá phân vùng {@code location_points} quá {@code retention.location_months} sau khi lưu đường đi rút gọn (Đ-09). */
class LocationRetentionIT extends IntegrationTestBase {

    static final Instant NOW = Instant.parse("2026-12-13T20:00:00Z");
    static final String OLD_PARTITION = "location_points_y2024m01";

    @Autowired
    JdbcClient jdbc;

    @Autowired
    SettingsApi settings;

    private LocationRetentionJob job;

    @BeforeEach
    void setUp() {
        var owner = JdbcClient.create(new DriverManagerDataSource(POSTGIS.getJdbcUrl(), "tms_owner", "owner"));
        owner.sql("drop table if exists tracking." + OLD_PARTITION).update();
        owner.sql("create table tracking." + OLD_PARTITION
                        + " partition of tracking.location_points for values from ('2024-01-01') to ('2024-02-01')")
                .update();
        owner.sql("delete from tracking.trip_tracks").update(); // tms_app không có quyền DELETE bảng này
        job = new LocationRetentionJob(jdbc, settings, Clock.fixed(NOW, ZoneOffset.UTC), new SimpleMeterRegistry());
    }

    @Test
    void P17_dropLocationPartitionSavesSimplifiedTrackFirst() {
        var tripA = UUID.randomUUID();
        var tripB = UUID.randomUUID();
        for (int i = 0; i < 20; i++) {
            point(tripA, "2024-01-10T00:%02d:00Z".formatted(i), 105.80 + i * 0.0001, 21.00);
            point(tripB, "2024-01-11T00:%02d:00Z".formatted(i), 106.00, 20.80 + i * 0.0001);
        }

        job.cleanup();

        assertThat(partitionExists()).isFalse();
        var counts = jdbc.sql(
                        "select trip_id, point_count, ST_NumPoints(path::geometry) as n from tracking.trip_tracks")
                .query()
                .listOfRows();
        assertThat(counts).hasSize(2);
        assertThat(counts).allSatisfy(row -> {
            assertThat(((Number) row.get("point_count")).intValue()).isEqualTo(20);
            assertThat(((Number) row.get("n")).intValue()).isBetween(2, 20);
        });
    }

    @Test
    void P17_keepsPartitionWithinRetention() {
        point(UUID.randomUUID(), "2024-01-10T00:00:00Z", 105.8, 21.0);

        // giữ 36 tháng: tháng 01/2024 (35 tháng trước) vẫn nằm trong hạn
        SettingsApi keep36 = new SettingsApi() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> T get(UUID companyId, SettingKey<T> key) {
                return (T) Integer.valueOf(36);
            }

            @Override
            public java.util.List<ReasonCodeSummary> listActiveReasonCodes(UUID companyId) {
                return java.util.List.of();
            }
        };
        new LocationRetentionJob(jdbc, keep36, Clock.fixed(NOW, ZoneOffset.UTC), new SimpleMeterRegistry()).cleanup();

        assertThat(partitionExists()).isTrue();
    }

    @Test
    void P17_refusesDropWhenTripHasNoTrack() {
        var trip = UUID.randomUUID();
        point(trip, "2024-01-10T00:00:00Z", 105.8, 21.0);

        assertThatThrownBy(() -> jdbc.sql("select tracking.drop_location_partition('2024-01-01')")
                        .query(Integer.class)
                        .single())
                .hasMessageContaining("trip_tracks");
        assertThat(partitionExists()).isTrue();
    }

    private void point(UUID trip, String at, double lon, double lat) {
        jdbc.sql("""
                insert into tracking.location_points (company_id, trip_id, source, recorded_at, geo)
                values (:c, :t, 'DEVICE', :at::timestamptz, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography)""")
                .param("c", UUID.randomUUID())
                .param("t", trip)
                .param("at", at)
                .param("lon", lon)
                .param("lat", lat)
                .update();
    }

    private boolean partitionExists() {
        return jdbc.sql("select to_regclass('tracking." + OLD_PARTITION + "') is not null")
                .query(Boolean.class)
                .single();
    }
}
