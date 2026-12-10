package vn.anlogistics.tms.execution.infrastructure;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class IncidentStore {

    private final JdbcClient jdbc;

    public IncidentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @param incidentType {@code null} khi là SOS */
    public record Row(
            UUID id,
            UUID companyId,
            UUID eventId,
            @Nullable UUID tripId,
            @Nullable UUID vehicleId,
            @Nullable String incidentType,
            @Nullable String note,
            @Nullable Double lat,
            @Nullable Double lon,
            Instant occurredAt) {}

    public void insert(Row row) {
        jdbc.sql("""
                        insert into execution.incidents (
                            id, company_id, event_id, trip_id, vehicle_id, is_sos, incident_type, note, geo,
                            occurred_at)
                        values (:id, :companyId, :eventId, :tripId, :vehicleId, :isSos, :type, :note,
                            case when cast(:lat as double precision) is null then null
                                 else ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography end,
                            :occurredAt)""")
                .param("id", row.id())
                .param("companyId", row.companyId())
                .param("eventId", row.eventId())
                .param("tripId", row.tripId())
                .param("vehicleId", row.vehicleId())
                .param("isSos", row.incidentType() == null)
                .param("type", row.incidentType(), Types.VARCHAR)
                .param("note", row.note(), Types.VARCHAR)
                .param("lat", row.lat(), Types.DOUBLE)
                .param("lon", row.lon(), Types.DOUBLE)
                .param("occurredAt", Timestamp.from(row.occurredAt()))
                .update();
    }
}
