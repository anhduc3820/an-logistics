package vn.anlogistics.tms.execution.infrastructure;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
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

    public void insert(Row row, Instant now) {
        jdbc.sql("""
                        insert into execution.billable_facts (
                            id, company_id, created_at, updated_at, trip_id, order_id, stop_id, fact_type,
                            value_numeric, value_text, flags, source_event_id)
                        values (:id, :companyId, :now, :now, :tripId, :orderId, :stopId, :factType, :number, :text,
                                string_to_array(:flags, ','), :sourceEventId)""")
                .param("id", row.id())
                .param("companyId", row.companyId())
                .param("now", Timestamp.from(now))
                .param("tripId", row.tripId())
                .param("orderId", row.orderId())
                .param("stopId", row.stopId())
                .param("factType", row.factType())
                .param("number", row.number(), java.sql.Types.NUMERIC)
                .param("text", row.text(), java.sql.Types.VARCHAR)
                .param("flags", String.join(",", row.flags()))
                .param("sourceEventId", row.sourceEventId())
                .update();
    }
}
