package vn.anlogistics.tms.execution.infrastructure;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BillableFactStore {

    private final JdbcClient jdbc;

    public BillableFactStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Row(
            UUID id,
            UUID companyId,
            UUID tripId,
            @Nullable UUID orderId,
            @Nullable UUID stopId,
            String factType,
            @Nullable BigDecimal number,
            @Nullable String text,
            List<String> flags,
            UUID sourceEventId) {}

    public record StoredFact(
            @Nullable UUID orderId,
            @Nullable UUID stopId,
            String factType,
            @Nullable BigDecimal number,
            @Nullable String text,
            List<String> flags,
            int revision) {}

    public void insert(Row row, Instant now) {
        upsert(row, 1, now);
    }

    public void upsert(Row row, int revision, Instant now) {
        jdbc.sql("""
                        insert into execution.billable_facts (
                            id, company_id, created_at, updated_at, version, trip_id, order_id, stop_id, fact_type,
                            value_numeric, value_text, flags, revision, source_event_id)
                        values (:id, :companyId, :now, :now, 0, :tripId, :orderId, :stopId, :factType, :number, :text,
                                :flags, :revision, :sourceEventId)
                        on conflict (trip_id, order_id, stop_id, fact_type) do update set
                            value_numeric = excluded.value_numeric,
                            value_text = excluded.value_text,
                            flags = excluded.flags,
                            revision = excluded.revision,
                            source_event_id = excluded.source_event_id,
                            updated_at = excluded.updated_at,
                            version = execution.billable_facts.version + 1""")
                .param("id", row.id())
                .param("companyId", row.companyId())
                .param("now", Timestamp.from(now))
                .param("tripId", row.tripId())
                .param("orderId", row.orderId())
                .param("stopId", row.stopId())
                .param("factType", row.factType())
                .param("number", row.number(), java.sql.Types.NUMERIC)
                .param("text", row.text(), java.sql.Types.VARCHAR)
                .param("flags", row.flags().toArray(String[]::new))
                .param("revision", revision)
                .param("sourceEventId", row.sourceEventId())
                .update();
    }

    public List<StoredFact> findByTrip(UUID companyId, UUID tripId) {
        return jdbc.sql("""
                        select order_id, stop_id, fact_type, value_numeric, value_text, flags, revision
                        from execution.billable_facts
                        where company_id = :companyId and trip_id = :tripId""")
                .param("companyId", companyId)
                .param("tripId", tripId)
                .query(BillableFactStore::mapStored)
                .list();
    }

    private static StoredFact mapStored(ResultSet rs, int rowNum) throws SQLException {
        Array arr = rs.getArray("flags");
        List<String> flags = List.of();
        if (arr != null) {
            try {
                flags = Arrays.stream((String[]) arr.getArray())
                        .filter(s -> s != null && !s.isEmpty())
                        .toList();
            } finally {
                arr.free();
            }
        }
        return new StoredFact(
                rs.getObject("order_id", UUID.class),
                rs.getObject("stop_id", UUID.class),
                rs.getString("fact_type"),
                rs.getBigDecimal("value_numeric"),
                rs.getString("value_text"),
                flags,
                rs.getInt("revision"));
    }
}
