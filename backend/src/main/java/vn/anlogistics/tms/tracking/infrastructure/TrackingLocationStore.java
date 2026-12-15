package vn.anlogistics.tms.tracking.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** {@code tracking.location_points} và {@code tracking.vehicle_last_positions} (tab 3 § Vị trí). */
@Repository
public class TrackingLocationStore {

    public record PhonePoint(
            Instant recordedAt,
            double lat,
            double lon,
            @Nullable Integer accuracyM) {}

    public record LastPosition(
            UUID vehicleId,
            String source,
            Instant recordedAt,
            double lat,
            double lon,
            @Nullable Float speedKmh,
            @Nullable Short headingDeg) {}

    private static final org.springframework.jdbc.core.RowMapper<LastPosition> POSITION =
            (rs, rowNum) -> new LastPosition(
                    rs.getObject("vehicle_id", UUID.class),
                    rs.getString("source"),
                    rs.getTimestamp("recorded_at").toInstant(),
                    rs.getDouble("lat"),
                    rs.getDouble("lon"),
                    (Float) rs.getObject("speed_kmh"),
                    (Short) rs.getObject("heading_deg"));

    private final JdbcClient jdbc;

    public TrackingLocationStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Ghi điểm điện thoại; {@code driverUserId} nằm ở cột {@code driver_id} (sự kiện không mang mã hồ sơ tài xế). */
    public void insertPhonePoint(
            UUID companyId,
            UUID driverUserId,
            @Nullable UUID vehicleId,
            @Nullable UUID tripId,
            PhonePoint point,
            Instant receivedAt) {
        jdbc.sql("""
                        insert into tracking.location_points (
                            company_id, vehicle_id, driver_id, trip_id, source, recorded_at, received_at, geo,
                            accuracy_m)
                        values (:companyId, :vehicleId, :driverId, :tripId, 'PHONE', :recordedAt, :receivedAt,
                                ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography, :accuracy)""")
                .param("companyId", companyId)
                .param("vehicleId", vehicleId)
                .param("driverId", driverUserId)
                .param("tripId", tripId)
                .param("recordedAt", Timestamp.from(point.recordedAt()))
                .param("receivedAt", Timestamp.from(receivedAt))
                .param("lon", point.lon())
                .param("lat", point.lat())
                .param(
                        "accuracy",
                        point.accuracyM() == null ? null : point.accuracyM().floatValue())
                .update();
    }

    /** Chiều dài đường nối các điểm của thiết bị trong khoảng thời gian; rỗng khi có ít hơn hai điểm. */
    public java.util.Optional<java.math.BigDecimal> deviceDistanceKm(
            UUID companyId, UUID vehicleId, Instant from, Instant to) {
        return jdbc.sql("""
                        select case when count(*) < 2 then null
                               else round((ST_Length(ST_MakeLine(geo::geometry order by recorded_at)::geography)
                                           / 1000)::numeric, 3) end as km
                        from tracking.location_points
                        where company_id = :companyId and vehicle_id = :vehicleId and source = 'DEVICE'
                          and recorded_at between :from and :to""")
                .param("companyId", companyId)
                .param("vehicleId", vehicleId)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query((rs, rowNum) -> java.util.Optional.ofNullable(rs.getBigDecimal("km")))
                .single();
    }

    /** Chỉ ghi đè khi điểm mới hơn điểm đang có: điểm đến muộn không kéo xe lùi về quá khứ. */
    public void upsertLastPosition(UUID companyId, UUID vehicleId, String source, PhonePoint point) {
        jdbc.sql("""
                        insert into tracking.vehicle_last_positions (
                            vehicle_id, company_id, source, recorded_at, geo)
                        values (:vehicleId, :companyId, :source, :recordedAt,
                                ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography)
                        on conflict (vehicle_id) do update set
                            source = excluded.source, recorded_at = excluded.recorded_at, geo = excluded.geo,
                            speed_kmh = null, heading_deg = null
                        where excluded.recorded_at > tracking.vehicle_last_positions.recorded_at""")
                .param("vehicleId", vehicleId)
                .param("companyId", companyId)
                .param("source", source)
                .param("recordedAt", Timestamp.from(point.recordedAt()))
                .param("lon", point.lon())
                .param("lat", point.lat())
                .update();
    }

    public java.util.Optional<LastPosition> lastPosition(UUID companyId, UUID vehicleId) {
        return lastPositions(companyId, vehicleId).stream().findFirst();
    }

    private List<LastPosition> lastPositions(UUID companyId, UUID vehicleId) {
        return jdbc.sql("""
                        select vehicle_id, source, recorded_at, ST_Y(geo::geometry) as lat, ST_X(geo::geometry) as lon,
                               speed_kmh, heading_deg
                        from tracking.vehicle_last_positions
                        where company_id = :companyId and vehicle_id = :vehicleId""")
                .param("companyId", companyId)
                .param("vehicleId", vehicleId)
                .query(POSITION)
                .list();
    }

    /** Vị trí mới nhất mỗi xe của công ty: một truy vấn, không qua cache (ADR-20). */
    public List<LastPosition> lastPositions(UUID companyId) {
        return jdbc.sql("""
                        select vehicle_id, source, recorded_at, ST_Y(geo::geometry) as lat, ST_X(geo::geometry) as lon,
                               speed_kmh, heading_deg
                        from tracking.vehicle_last_positions
                        where company_id = :companyId
                        order by vehicle_id""").param("companyId", companyId).query(POSITION).list();
    }
}
