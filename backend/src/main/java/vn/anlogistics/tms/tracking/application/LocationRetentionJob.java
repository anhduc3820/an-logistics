package vn.anlogistics.tms.tracking.application;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import java.util.regex.Pattern;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Việc dọn 03:00: phân vùng {@code tracking.location_points} cũ hơn {@code retention.location_months}. Trước khi
 * {@code DROP}, lưu đường đi rút gọn (~20 m) của từng chuyến vào {@code tracking.trip_tracks}; hàm
 * {@code drop_location_partition} từ chối xoá nếu còn chuyến chưa có đường đi (tab 3 § thời hạn lưu, Đ-09).
 * Phân vùng dùng chung mọi công ty nên lấy hạn dài nhất trong các công ty.
 */
@Component
class LocationRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(LocationRetentionJob.class);
    private static final Pattern PARTITION = Pattern.compile("^location_points_y(\\d{4})m(\\d{2})$");
    static final double TOLERANCE_M = 20.0;

    private final JdbcClient jdbc;
    private final SettingsApi settings;
    private final Clock clock;
    private final MeterRegistry meters;

    LocationRetentionJob(JdbcClient jdbc, SettingsApi settings, Clock clock, MeterRegistry meters) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.clock = clock;
        this.meters = meters;
    }

    @SystemOnly
    @Scheduled(cron = "0 5 3 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "tracking.locationRetention", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    void cleanup() {
        LocalDate cutoff = BusinessTime.today(clock).withDayOfMonth(1).minusMonths(retentionMonths());
        int dropped = 0;
        for (String partition : partitionNames()) {
            var m = PARTITION.matcher(partition);
            if (!m.matches()) {
                continue;
            }
            var month = LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), 1);
            if (month.isBefore(cutoff)) {
                saveTracks(partition);
                dropped += jdbc.sql("select tracking.drop_location_partition(:m)")
                        .param("m", java.sql.Date.valueOf(month))
                        .query(Integer.class)
                        .single();
            }
        }
        meters.counter("tms.cleanup.runs", "job", "location").increment();
        log.info("Cleanup tracking: location_points partitions dropped={}", dropped);
    }

    private int retentionMonths() {
        int months = SettingKey.RETENTION_LOCATION_MONTHS.defaultValue();
        for (UUID company :
                jdbc.sql("select id from shared.companies").query(UUID.class).list()) {
            months = Math.max(months, settings.get(company, SettingKey.RETENTION_LOCATION_MONTHS));
        }
        return months;
    }

    private java.util.List<String> partitionNames() {
        return jdbc.sql("""
                select c.relname from pg_inherits i
                join pg_class c on c.oid = i.inhrelid
                join pg_namespace n on n.oid = c.relnamespace
                where i.inhparent = 'tracking.location_points'::regclass and n.nspname = 'tracking'
                order by c.relname""").query(String.class).list();
    }

    /** {@code partition} đã khớp {@link #PARTITION}, nên an toàn khi ghép vào câu lệnh. */
    private void saveTracks(String partition) {
        jdbc.sql("""
                insert into tracking.trip_tracks (trip_id, company_id, vehicle_id, path, point_count, tolerance_m)
                select t.trip_id, t.company_id, t.vehicle_id,
                       ST_Transform(ST_Simplify(ST_Transform(t.line, 32648), :tol, true), 4326)::geography,
                       t.n, :tol
                from (
                  select p.trip_id,
                         (array_agg(p.company_id))[1] as company_id,
                         (array_agg(p.vehicle_id order by p.recorded_at))[1] as vehicle_id,
                         count(*) as n,
                         case when count(*) = 1
                              then ST_MakeLine((array_agg(p.geo::geometry))[1], (array_agg(p.geo::geometry))[1])
                              else ST_MakeLine(array_agg(p.geo::geometry order by p.recorded_at)) end as line
                  from tracking.location_points p
                  where p.trip_id in (
                      select distinct q.trip_id from tracking.%s q
                      where q.trip_id is not null
                        and not exists (select 1 from tracking.trip_tracks k where k.trip_id = q.trip_id))
                  group by p.trip_id
                ) t
                on conflict (trip_id) do nothing""".formatted(partition)).param("tol", TOLERANCE_M).update();
    }
}
