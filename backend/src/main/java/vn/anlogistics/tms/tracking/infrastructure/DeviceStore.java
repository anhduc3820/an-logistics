package vn.anlogistics.tms.tracking.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.tracking.domain.VehiclePositionProvider.DevicePosition;

/** Ghép thiết bị, chuyến đang chạy và trạng thái hỏi nguồn vị trí (TRK-02). */
@Repository
public class DeviceStore {

    public record Mapping(
            UUID id, UUID companyId, String deviceId, UUID vehicleId, String plateNormalized, Instant activeFrom) {}

    public record RunningTrip(
            UUID companyId,
            UUID tripId,
            UUID vehicleId,
            Instant startedAt,
            @Nullable Instant lastRecordedAt,
            @Nullable Instant staleNotifiedAt) {}

    public record PollState(@Nullable String cursor, Instant polledAt, long pollCount) {}

    private static final String MAPPING_COLUMNS =
            "id, company_id, device_id, vehicle_id, plate_normalized, active_from";

    private final JdbcClient jdbc;

    public DeviceStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Mapping> activeMappings(UUID companyId) {
        return jdbc.sql("select " + MAPPING_COLUMNS
                        + " from tracking.device_mappings where company_id = :companyId and active_to is null"
                        + " order by device_id")
                .param("companyId", companyId)
                .query(Mapping.class)
                .list();
    }

    /** Mọi ghép đang hiệu lực, cho việc nền. */
    public List<Mapping> allActiveMappings() {
        return jdbc.sql("select " + MAPPING_COLUMNS + " from tracking.device_mappings where active_to is null")
                .query(Mapping.class)
                .list();
    }

    List<String> activeDeviceIds() {
        return jdbc.sql("select device_id from tracking.device_mappings where active_to is null order by device_id")
                .query(String.class)
                .list();
    }

    public void closeMapping(UUID companyId, UUID id, Instant now, UUID actorId) {
        jdbc.sql("""
                        update tracking.device_mappings
                        set active_to = :now, updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id and active_to is null""")
                .param("companyId", companyId)
                .param("id", id)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    public void insertMapping(Mapping mapping, UUID actorId) {
        jdbc.sql("""
                        insert into tracking.device_mappings (
                            id, company_id, created_at, created_by, updated_at, updated_by, device_id, vehicle_id,
                            plate_normalized, active_from)
                        values (:id, :companyId, :from, :actorId, :from, :actorId, :deviceId, :vehicleId, :plate,
                            :from)""")
                .param("id", mapping.id())
                .param("companyId", mapping.companyId())
                .param("actorId", actorId)
                .param("deviceId", mapping.deviceId())
                .param("vehicleId", mapping.vehicleId())
                .param("plate", mapping.plateNormalized())
                .param("from", Timestamp.from(mapping.activeFrom()))
                .update();
    }

    public void tripStarted(UUID companyId, UUID tripId, UUID vehicleId, Instant startedAt) {
        jdbc.sql("""
                        insert into tracking.active_trips (trip_id, company_id, vehicle_id, started_at)
                        values (:tripId, :companyId, :vehicleId, :startedAt)
                        on conflict (trip_id) do nothing""")
                .param("tripId", tripId)
                .param("companyId", companyId)
                .param("vehicleId", vehicleId)
                .param("startedAt", Timestamp.from(startedAt))
                .update();
    }

    /** Sự kiện kết thúc có thể tới trước sự kiện bắt đầu: vẫn ghi dòng đã đóng. */
    public void tripEnded(UUID companyId, UUID tripId, Instant endedAt) {
        jdbc.sql("""
                        insert into tracking.active_trips (trip_id, company_id, ended_at)
                        values (:tripId, :companyId, :endedAt)
                        on conflict (trip_id) do update set ended_at = excluded.ended_at""")
                .param("tripId", tripId)
                .param("companyId", companyId)
                .param("endedAt", Timestamp.from(endedAt))
                .update();
    }

    public Optional<UUID> runningTripOf(UUID companyId, UUID vehicleId) {
        return jdbc.sql("""
                        select trip_id from tracking.active_trips
                        where company_id = :companyId and vehicle_id = :vehicleId and ended_at is null
                        order by started_at desc limit 1""")
                .param("companyId", companyId)
                .param("vehicleId", vehicleId)
                .query(UUID.class)
                .optional();
    }

    /** Chuyến đang chạy của xe có gắn thiết bị: chỉ những xe này mới xét mất tín hiệu (Đ-42). */
    public List<RunningTrip> runningTripsWithDevice() {
        return jdbc.sql("""
                        select t.company_id, t.trip_id, t.vehicle_id, t.started_at,
                               p.recorded_at as last_recorded_at, t.stale_notified_at
                        from tracking.active_trips t
                        join tracking.device_mappings m
                          on m.company_id = t.company_id and m.vehicle_id = t.vehicle_id and m.active_to is null
                        left join tracking.vehicle_last_positions p on p.vehicle_id = t.vehicle_id
                        where t.ended_at is null and t.vehicle_id is not null""").query(RunningTrip.class).list();
    }

    public void setStaleNotified(UUID tripId, @Nullable Instant at) {
        jdbc.sql("update tracking.active_trips set stale_notified_at = :at where trip_id = :tripId")
                .param("at", at == null ? null : Timestamp.from(at))
                .param("tripId", tripId)
                .update();
    }

    public Optional<PollState> pollState(String source) {
        return jdbc.sql("""
                        select cursor_value as cursor, polled_at, poll_count from tracking.poll_state
                        where source = :source""").param("source", source).query(PollState.class).optional();
    }

    public void savePollState(String source, @Nullable String cursor, Instant polledAt) {
        jdbc.sql("""
                        insert into tracking.poll_state (source, cursor_value, polled_at, poll_count)
                        values (:source, :cursor, :polledAt, 1)
                        on conflict (source) do update set cursor_value = excluded.cursor_value,
                            polled_at = excluded.polled_at, poll_count = tracking.poll_state.poll_count + 1""")
                .param("source", source)
                .param("cursor", cursor)
                .param("polledAt", Timestamp.from(polledAt))
                .update();
    }

    /** @return {@code false} khi điểm này của xe đã có (hỏi lại nguồn) */
    public boolean insertDevicePoint(
            UUID companyId, UUID vehicleId, @Nullable UUID tripId, DevicePosition p, Instant receivedAt) {
        return jdbc.sql("""
                        insert into tracking.location_points (
                            company_id, vehicle_id, trip_id, source, recorded_at, received_at, geo, speed_kmh,
                            heading_deg, device_odometer_km)
                        values (:companyId, :vehicleId, :tripId, 'DEVICE', :recordedAt, :receivedAt,
                                ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography, :speed, :heading, :odometer)
                        on conflict do nothing""")
                        .param("companyId", companyId)
                        .param("vehicleId", vehicleId)
                        .param("tripId", tripId)
                        .param("recordedAt", Timestamp.from(p.recordedAt()))
                        .param("receivedAt", Timestamp.from(receivedAt))
                        .param("lon", p.lon())
                        .param("lat", p.lat())
                        .param("speed", p.speedKmh())
                        .param("heading", p.headingDeg())
                        .param("odometer", p.odometerKm())
                        .update()
                == 1;
    }

    public void upsertDevicePosition(UUID companyId, UUID vehicleId, DevicePosition p) {
        jdbc.sql("""
                        insert into tracking.vehicle_last_positions (
                            vehicle_id, company_id, source, recorded_at, geo, speed_kmh, heading_deg)
                        values (:vehicleId, :companyId, 'DEVICE', :recordedAt,
                                ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography, :speed, :heading)
                        on conflict (vehicle_id) do update set
                            source = excluded.source, recorded_at = excluded.recorded_at, geo = excluded.geo,
                            speed_kmh = excluded.speed_kmh, heading_deg = excluded.heading_deg
                        where excluded.recorded_at > tracking.vehicle_last_positions.recorded_at""")
                .param("vehicleId", vehicleId)
                .param("companyId", companyId)
                .param("recordedAt", Timestamp.from(p.recordedAt()))
                .param("lon", p.lon())
                .param("lat", p.lat())
                .param("speed", p.speedKmh())
                .param("heading", p.headingDeg())
                .update();
    }

    public void insertRawSample(String payloadJson) {
        jdbc.sql("insert into tracking.provider_raw_samples (payload) values (cast(:payload as jsonb))")
                .param("payload", payloadJson)
                .update();
    }
}
