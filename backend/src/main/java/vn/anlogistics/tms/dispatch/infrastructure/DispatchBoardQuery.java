package vn.anlogistics.tms.dispatch.infrastructure;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.dispatch.domain.TripStatus;

/** Một câu truy vấn cho mọi chuyến trên màn hình điều phối, chỉ trong schema {@code dispatch} (DSP-03). */
@Repository
public class DispatchBoardQuery {

    public record BoardTripRow(
            UUID id,
            String code,
            TripStatus status,
            @Nullable UUID vehicleId,
            @Nullable UUID trailerId,
            @Nullable UUID driverId,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt,
            @Nullable Instant firstSeenAt,
            int stopCount,
            int finishedStopCount,
            @Nullable String nextStopAddress,
            long version) {}

    /** Công khai để kiểm thử chạy {@code EXPLAIN} đúng câu đang dùng. */
    public static final String TRIPS_SQL = """
                        select t.id, t.code, t.status, t.vehicle_id, t.trailer_id, t.driver_id, t.planned_start_at,
                               t.planned_end_at, t.first_seen_at, t.version, c.stop_count, c.finished_count,
                               n.address_text as next_address
                        from dispatch.trips t
                        cross join lateral (
                            select count(*) filter (where s.status <> 'CANCELLED') as stop_count,
                                   count(*) filter (where s.status in
                                       ('DONE','DONE_WITH_ISSUES','FAILED','SKIPPED')) as finished_count
                            from dispatch.stops s where s.trip_id = t.id) c
                        left join lateral (
                            select s.address_text from dispatch.stops s
                            where s.trip_id = t.id and s.status in ('PENDING','EN_ROUTE','ARRIVED','IN_SERVICE')
                            order by s.seq limit 1) n on true
                        where t.company_id = :companyId and t.status <> 'CANCELLED'
                          and ((t.planned_start_at < :to
                                and coalesce(t.planned_end_at, t.planned_start_at) >= :from)
                               or (t.status = 'DRAFT' and t.planned_start_at is null)
                               or (t.status = 'IN_PROGRESS' and :today))
                        order by t.planned_start_at nulls last, t.code""";

    private final JdbcClient jdbc;

    public DispatchBoardQuery(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Chuyến chưa huỷ có giờ dự kiến giao với {@code [from, to)}, kèm chuyến nháp chưa có giờ.
     *
     * @param today đang xem hôm nay: kèm mọi chuyến đang chạy, kể cả đã quá giờ dự kiến (Đ-77)
     */
    public List<BoardTripRow> trips(UUID companyId, Instant from, Instant to, boolean today) {
        return jdbc.sql(TRIPS_SQL)
                .param("companyId", companyId)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .param("today", today)
                .query(DispatchBoardQuery::map)
                .list();
    }

    private static BoardTripRow map(ResultSet rs, int rowNum) throws SQLException {
        return new BoardTripRow(
                rs.getObject("id", UUID.class),
                rs.getString("code"),
                TripStatus.valueOf(rs.getString("status")),
                rs.getObject("vehicle_id", UUID.class),
                rs.getObject("trailer_id", UUID.class),
                rs.getObject("driver_id", UUID.class),
                instant(rs, "planned_start_at"),
                instant(rs, "planned_end_at"),
                instant(rs, "first_seen_at"),
                rs.getInt("stop_count"),
                rs.getInt("finished_count"),
                rs.getString("next_address"),
                rs.getLong("version"));
    }

    private static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
        var value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
