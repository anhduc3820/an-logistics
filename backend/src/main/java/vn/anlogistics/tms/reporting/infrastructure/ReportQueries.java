package vn.anlogistics.tms.reporting.infrastructure;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.reporting.domain.GroupBy;
import vn.anlogistics.tms.reporting.domain.ReportPeriod;

/** Đọc các view của schema {@code reporting}; mọi câu đều lọc theo công ty. */
@Repository
public class ReportQueries {

    private static final String IN_PERIOD =
            " where v.company_id = :companyId and v.business_date between :from and :to";

    private final JdbcClient jdbc;

    ReportQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Khoá và nhãn nhóm; {@code groupBy} rỗng là gộp cả kỳ. {@code CUSTOMER} cần nguồn có cột khách. */
    private static String selectGroup(@Nullable GroupBy groupBy) {
        if (groupBy == null) {
            return "select 'all' as key, 'all' as label";
        }
        return switch (groupBy) {
            case DAY -> "select v.business_date::text as key, max(v.business_date::text) as label";
            case VEHICLE -> "select coalesce(v.vehicle_key, '') as key, max(coalesce(v.vehicle_plate, '—')) as label";
            case DRIVER -> "select coalesce(v.driver_key, '') as key, max(coalesce(v.driver_name, '—')) as label";
            case CUSTOMER -> "select v.customer_id::text as key, max(v.customer_name) as label";
        };
    }

    public record TripRow(
            String key,
            String label,
            long trips,
            long kmValid,
            long ownTrips,
            long backfilled,
            long withException,
            @Nullable BigDecimal totalKm,
            @Nullable BigDecimal emptyKm,
            @Nullable BigDecimal totalKmWithEmpty) {}

    public record CountRow(String key, String label, long matched, long total) {}

    public record DayCountRow(String key, String label, long days) {}

    public record OrderCounts(
            long ended, long firstAttempt, long customerRescheduled, long paperworkRequired, long paperworkOnTime) {}

    public record Reliability(long runningMinutes, long positionMinutes, long events, long syncedEvents) {}

    public record Durations(
            String customerName,
            @Nullable String locationName,
            long stops,
            @Nullable BigDecimal waitMedian,
            @Nullable BigDecimal waitP90,
            @Nullable BigDecimal handlingMedian,
            @Nullable BigDecimal handlingP90) {}

    public record ExceptionRow(String type, @Nullable String reasonCode, long trips) {}

    public List<TripRow> trips(UUID companyId, ReportPeriod period, @Nullable GroupBy groupBy) {
        // theo khách: một chuyến tính cho từng khách có hàng trên chuyến
        String source = groupBy == GroupBy.CUSTOMER
                ? "(select t.*, c.customer_id, c.customer_name from reporting.v_trips t"
                        + " join reporting.v_trip_customers c on c.trip_id = t.trip_id) v"
                : "reporting.v_trips v";
        String sql = selectGroup(groupBy)
                + ", count(*) as trips,"
                + " count(*) filter (where v.km_valid) as km_valid,"
                + " count(*) filter (where v.kind = 'OWN') as own_trips,"
                + " count(*) filter (where v.kind = 'OWN' and v.backfilled) as backfilled,"
                + " count(*) filter (where v.has_exception) as with_exception,"
                + " sum(v.total_km) as total_km, sum(v.empty_km) as empty_km,"
                + " sum(v.total_km) filter (where v.empty_km is not null) as total_km_with_empty"
                + " from " + source + IN_PERIOD + group(groupBy);
        return query(sql, companyId, period)
                .query((rs, i) -> new TripRow(
                        rs.getString("key"),
                        rs.getString("label"),
                        rs.getLong("trips"),
                        rs.getLong("km_valid"),
                        rs.getLong("own_trips"),
                        rs.getLong("backfilled"),
                        rs.getLong("with_exception"),
                        rs.getBigDecimal("total_km"),
                        rs.getBigDecimal("empty_km"),
                        rs.getBigDecimal("total_km_with_empty")))
                .list();
    }

    public List<CountRow> evidence(UUID companyId, ReportPeriod period, @Nullable GroupBy groupBy) {
        String sql = selectGroup(groupBy)
                + ", count(*) filter (where v.evidence_complete) as matched, count(*) as total"
                + " from reporting.v_delivery_tasks v" + IN_PERIOD + group(groupBy);
        return query(sql, companyId, period).query(ReportQueries::countRow).list();
    }

    /** Điểm có khung giờ, đúng giờ khi giờ đến nằm trong khung nới thêm dung sai hai phía. */
    public List<CountRow> onTime(UUID companyId, ReportPeriod period, @Nullable GroupBy groupBy, int toleranceMinutes) {
        String sql = selectGroup(groupBy)
                + ", count(distinct v.stop_id) filter (where"
                + " (v.window_from is null or v.arrived_at >= v.window_from - make_interval(mins => :tolerance))"
                + " and (v.window_to is null or v.arrived_at <= v.window_to + make_interval(mins => :tolerance)))"
                + " as matched, count(distinct v.stop_id) as total"
                + " from reporting.v_stop_times v" + IN_PERIOD
                + " and (v.window_from is not null or v.window_to is not null)" + group(groupBy);
        return query(sql, companyId, period)
                .param("tolerance", toleranceMinutes)
                .query(ReportQueries::countRow)
                .list();
    }

    /**
     * Số cặp (xe, ngày) có chuyến đã hoàn thành của xe công ty, kể cả chuyến chạy qua nhiều ngày; nhóm theo ngày, theo
     * xe, hoặc gộp cả kỳ.
     */
    public List<DayCountRow> vehicleDays(UUID companyId, ReportPeriod period, @Nullable GroupBy groupBy) {
        String key =
                groupBy == GroupBy.DAY ? "d.day::date::text" : groupBy == GroupBy.VEHICLE ? "v.vehicle_key" : "'all'";
        String label = groupBy == GroupBy.VEHICLE ? "max(coalesce(v.vehicle_plate, '—'))" : "max(" + key + ")";
        String sql = "select " + key + " as key, " + label + " as label,"
                + " count(distinct (v.vehicle_key, d.day)) as days"
                + " from reporting.v_trips v"
                + " cross join lateral generate_series(v.started_date, v.business_date, interval '1 day') d(day)"
                + " where v.company_id = :companyId and v.kind = 'OWN' and v.vehicle_key is not null"
                + " and d.day::date between :from and :to group by 1";
        return query(sql, companyId, period)
                .query((rs, i) -> new DayCountRow(rs.getString("key"), rs.getString("label"), rs.getLong("days")))
                .list();
    }

    public long fleetSize(UUID companyId) {
        return jdbc.sql("select count(*) from reporting.v_fleet where company_id = :companyId")
                .param("companyId", companyId)
                .query(Long.class)
                .single();
    }

    public OrderCounts orders(UUID companyId, ReportPeriod period) {
        String sql = "select count(*) as ended,"
                + " count(*) filter (where v.first_attempt_success) as first_attempt,"
                + " count(*) filter (where v.customer_rescheduled) as customer_rescheduled,"
                + " count(*) filter (where v.paperwork_required) as paperwork_required,"
                + " count(*) filter (where v.paperwork_required and v.paperwork_on_time) as paperwork_on_time"
                + " from reporting.v_orders v" + IN_PERIOD;
        return query(sql, companyId, period)
                .query((rs, i) -> new OrderCounts(
                        rs.getLong("ended"),
                        rs.getLong("first_attempt"),
                        rs.getLong("customer_rescheduled"),
                        rs.getLong("paperwork_required"),
                        rs.getLong("paperwork_on_time")))
                .single();
    }

    public Reliability reliability(UUID companyId, ReportPeriod period) {
        String sql = "select coalesce(sum(v.running_minutes), 0) as running,"
                + " coalesce(sum(least(v.device_position_minutes, v.running_minutes)), 0) as positions,"
                + " coalesce(sum(v.events_total), 0) as events,"
                + " coalesce(sum(v.events_synced_2min), 0) as synced"
                + " from reporting.v_data_reliability v" + IN_PERIOD;
        return query(sql, companyId, period)
                .query((rs, i) -> new Reliability(
                        rs.getLong("running"), rs.getLong("positions"), rs.getLong("events"), rs.getLong("synced")))
                .single();
    }

    public @Nullable BigDecimal dispatchMedian(UUID companyId, ReportPeriod period) {
        String sql = "select round(percentile_cont(0.5) within group (order by v.dispatch_minutes)::numeric, 1)"
                + " as median from reporting.v_dispatch_times v" + IN_PERIOD;
        return query(sql, companyId, period)
                .query((rs, i) -> Optional.ofNullable(rs.getBigDecimal("median")))
                .single()
                .orElse(null);
    }

    public List<Durations> durations(UUID companyId, ReportPeriod period) {
        String sql = "select v.customer_name, v.location_name, count(*) as stops,"
                + percentile("wait_min", "0.5", "wait_median")
                + "," + percentile("wait_min", "0.9", "wait_p90")
                + "," + percentile("handling_min", "0.5", "handling_median")
                + "," + percentile("handling_min", "0.9", "handling_p90")
                + " from reporting.v_stop_times v" + IN_PERIOD
                + " group by v.customer_id, v.customer_name, v.location_id, v.location_name"
                + " order by v.customer_name, v.location_name nulls last";
        return query(sql, companyId, period)
                .query((rs, i) -> new Durations(
                        rs.getString("customer_name"),
                        rs.getString("location_name"),
                        rs.getLong("stops"),
                        rs.getBigDecimal("wait_median"),
                        rs.getBigDecimal("wait_p90"),
                        rs.getBigDecimal("handling_median"),
                        rs.getBigDecimal("handling_p90")))
                .list();
    }

    public List<ExceptionRow> exceptions(UUID companyId, ReportPeriod period) {
        String sql = "select v.exception_type, v.reason_code, count(distinct v.trip_id) as trips"
                + " from reporting.v_exceptions v" + IN_PERIOD
                + " group by 1, 2 order by 3 desc, 1, 2";
        return query(sql, companyId, period)
                .query((rs, i) -> new ExceptionRow(
                        rs.getString("exception_type"), rs.getString("reason_code"), rs.getLong("trips")))
                .list();
    }

    private static String group(@Nullable GroupBy groupBy) {
        return groupBy == null ? "" : " group by 1";
    }

    private static String percentile(String column, String fraction, String alias) {
        return " round(percentile_cont(" + fraction + ") within group (order by v." + column + ")::numeric, 1) as "
                + alias;
    }

    private static CountRow countRow(ResultSet rs, int rowNum) throws SQLException {
        return new CountRow(rs.getString("key"), rs.getString("label"), rs.getLong("matched"), rs.getLong("total"));
    }

    private JdbcClient.StatementSpec query(String sql, UUID companyId, ReportPeriod period) {
        return jdbc.sql(sql)
                .param("companyId", companyId)
                .param("from", period.from())
                .param("to", period.to());
    }

    /** Một ca trong kỳ (theo ngày nghiệp vụ của giờ mở ca); {@code endedAt} trống là ca còn mở. */
    public record ShiftRow(
            UUID shiftId,
            UUID driverUserId,
            String driverName,
            Instant startedAt,
            @Nullable Instant endedAt,
            @Nullable String endReason,
            LocalDate businessDate) {}

    public List<ShiftRow> shifts(UUID companyId, ReportPeriod period) {
        return jdbc.sql("""
                        select v.shift_id, v.driver_user_id, v.driver_name, v.started_at, v.ended_at, v.end_reason,
                               v.business_date
                        from reporting.v_shifts v
                        where v.company_id = :companyId and v.business_date between :from and :to
                        order by v.driver_name, v.started_at, v.shift_id""")
                .param("companyId", companyId)
                .param("from", java.sql.Date.valueOf(period.from()))
                .param("to", java.sql.Date.valueOf(period.to()))
                .query((rs, n) -> new ShiftRow(
                        rs.getObject("shift_id", UUID.class),
                        rs.getObject("driver_user_id", UUID.class),
                        rs.getString("driver_name"),
                        rs.getTimestamp("started_at").toInstant(),
                        rs.getTimestamp("ended_at") == null
                                ? null
                                : rs.getTimestamp("ended_at").toInstant(),
                        rs.getString("end_reason"),
                        rs.getDate("business_date").toLocalDate()))
                .list();
    }
}
