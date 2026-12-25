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

    /** Xếp hàng mọi lần tính dữ kiện của một chuyến đến hết giao dịch; gọi trước khi đọc chuyến và dữ kiện cũ. */
    public void lockTrip(UUID companyId, UUID tripId) {
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .param("key", "execution:billable-facts:" + companyId + ":" + tripId)
                .query((rs, rowNum) -> Boolean.TRUE)
                .single();
    }

    /**
     * Không ghi đè bản có {@code revision} cao hơn: báo lỗi để outbox phát lại. Bản cùng {@code revision} được ghi, vì
     * một lần tính có thể có hai dữ kiện cùng khoá (hai điểm giao lại của một đơn tại một điểm dừng).
     */
    public void upsert(Row row, int revision, Instant now) {
        int written = jdbc.sql("""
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
                            version = execution.billable_facts.version + 1
                        where execution.billable_facts.revision <= excluded.revision""")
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
        if (written == 0) {
            throw new IllegalStateException(
                    "Dữ kiện phát sinh đã có revision cao hơn " + revision + ", tripId=" + row.tripId());
        }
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
