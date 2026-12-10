package vn.anlogistics.tms.execution.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;
import vn.anlogistics.tms.execution.domain.DriverEventStoredResult;
import vn.anlogistics.tms.execution.domain.EventLocation;

/** Kho ghi bất biến cho {@code execution.driver_events} và {@code execution.event_locations} (BR-15, Đ-02, Đ-29). */
@Repository
public class DriverEventStore {

    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;

    public DriverEventStore(JdbcClient jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public boolean existsById(UUID eventId) {
        Boolean exists = jdbc.sql("select exists(select 1 from execution.driver_events where id = :id)")
                .param("id", eventId)
                .query(Boolean.class)
                .single();
        return Boolean.TRUE.equals(exists);
    }

    /** Người lái của chuyến và người nhập thay (BR-18). */
    public record Entry(@Nullable UUID driverId, @Nullable UUID enteredBy) {}

    public boolean insertIfAbsent(
            UUID eventId,
            UUID companyId,
            UUID driverUserId,
            UUID deviceId,
            @Nullable UUID tripId,
            @Nullable UUID stopId,
            @Nullable UUID stopTaskId,
            String type,
            Map<String, Object> payload,
            Instant deviceTime,
            Instant serverTime,
            DriverEventStoredResult result,
            List<String> flags) {
        return insert(
                eventId,
                companyId,
                driverUserId,
                deviceId,
                tripId,
                stopId,
                stopTaskId,
                type,
                payload,
                deviceTime,
                serverTime,
                result,
                flags,
                "DRIVER_APP",
                new Entry(null, null));
    }

    /** Sự kiện do điều phối nhập thay: {@code source = BACKFILL}, không có thiết bị. */
    public boolean insertBackfill(
            UUID eventId,
            UUID companyId,
            @Nullable UUID driverUserId,
            Entry entry,
            UUID tripId,
            @Nullable UUID stopId,
            @Nullable UUID stopTaskId,
            String type,
            Map<String, Object> payload,
            Instant deviceTime,
            Instant serverTime,
            DriverEventStoredResult result,
            List<String> flags) {
        return insert(
                eventId,
                companyId,
                driverUserId,
                null,
                tripId,
                stopId,
                stopTaskId,
                type,
                payload,
                deviceTime,
                serverTime,
                result,
                flags,
                "BACKFILL",
                entry);
    }

    private boolean insert(
            UUID eventId,
            UUID companyId,
            @Nullable UUID driverUserId,
            @Nullable UUID deviceId,
            @Nullable UUID tripId,
            @Nullable UUID stopId,
            @Nullable UUID stopTaskId,
            String type,
            Map<String, Object> payload,
            Instant deviceTime,
            Instant serverTime,
            DriverEventStoredResult result,
            List<String> flags,
            String source,
            Entry entry) {
        String payloadJson = objectMapper.writeValueAsString(payload);
        String[] flagsArray = flags.toArray(String[]::new);
        int inserted = jdbc.sql("""
                        insert into execution.driver_events (
                            id, company_id, driver_user_id, device_id, trip_id, stop_id, stop_task_id,
                            type, payload, device_time, server_time, source, result, flags, driver_id, entered_by
                        ) values (
                            :id, :companyId, :driverUserId, :deviceId, :tripId, :stopId, :stopTaskId,
                            :type, cast(:payload as jsonb), :deviceTime, :serverTime, :source, :result, :flags, :driverId, :enteredBy
                        )
                        on conflict (id) do nothing""")
                .param("id", eventId)
                .param("companyId", companyId)
                .param("driverUserId", driverUserId)
                .param("deviceId", deviceId)
                .param("tripId", tripId)
                .param("stopId", stopId)
                .param("stopTaskId", stopTaskId)
                .param("type", type)
                .param("payload", payloadJson)
                .param("deviceTime", Timestamp.from(deviceTime))
                .param("serverTime", Timestamp.from(serverTime))
                .param("result", result.name())
                .param("flags", flagsArray)
                .param("source", source)
                .param("driverId", entry.driverId())
                .param("enteredBy", entry.enteredBy())
                .update();
        return inserted == 1;
    }

    public void insertEventLocation(UUID eventId, UUID companyId, Instant deviceTime, EventLocation location) {
        jdbc.sql("""
                        insert into execution.event_locations (event_id, company_id, device_time, geo, accuracy_m)
                        values (
                            :eventId, :companyId, :deviceTime,
                            ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography,
                            :accuracyM
                        )
                        on conflict (event_id, device_time) do nothing""")
                .param("eventId", eventId)
                .param("companyId", companyId)
                .param("deviceTime", Timestamp.from(deviceTime))
                .param("lon", location.lon())
                .param("lat", location.lat())
                .param("accuracyM", location.accuracyM())
                .update();
    }
}
