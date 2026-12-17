package vn.anlogistics.tms.documents.infrastructure;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.documents.domain.PaperworkFilter;
import vn.anlogistics.tms.documents.domain.PaperworkStatus;

/** Đọc ghi {@code documents.paperwork}. Không xoá dòng. */
@Repository
public class PaperworkStore {

    public record Row(
            UUID id,
            UUID orderId,
            UUID customerId,
            @Nullable UUID driverId,
            PaperworkStatus status,
            boolean returnRequired,
            @Nullable Instant collectedAt,
            @Nullable UUID collectedEventId,
            @Nullable Instant receivedAt,
            @Nullable UUID receivedBy,
            @Nullable Instant returnedAt,
            @Nullable UUID returnedBy,
            @Nullable String note,
            long version) {}

    private static final String COLUMNS = """
            id, order_id, customer_id, driver_id, status, return_required, collected_at, collected_event_id,
            received_at, received_by, returned_at, returned_by, note, version""";

    /** Không truyền trạng thái thì chỉ lấy đơn còn nợ: chưa về văn phòng, hoặc còn phải trả khách. */
    private static final String FILTER = """
             from documents.paperwork
            where company_id = :companyId
              and (status = :status or (cast(:status as text) is null
                   and (status in ('NOT_COLLECTED','COLLECTED_BY_DRIVER')
                        or (status = 'RECEIVED_BY_OFFICE' and return_required))))
              and (cast(:driverId as uuid) is null or driver_id = :driverId)
              and (cast(:customerId as uuid) is null or customer_id = :customerId)
              and (cast(:from as timestamptz) is null or created_at >= :from)
              and (cast(:to as timestamptz) is null or created_at < :to)""";

    private final JdbcClient jdbc;

    public PaperworkStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @return {@code false} khi đơn đã có bản ghi */
    public boolean insert(
            UUID companyId,
            UUID id,
            UUID orderId,
            UUID customerId,
            PaperworkStatus status,
            boolean returnRequired,
            Instant now) {
        return jdbc.sql("""
                        insert into documents.paperwork
                          (id, company_id, order_id, customer_id, status, return_required, created_at, updated_at)
                        values (:id, :companyId, :orderId, :customerId, :status, :returnRequired, :now, :now)
                        on conflict (order_id) do nothing""")
                        .param("id", id)
                        .param("companyId", companyId)
                        .param("orderId", orderId)
                        .param("customerId", customerId)
                        .param("status", status.name())
                        .param("returnRequired", returnRequired)
                        .param("now", Timestamp.from(now))
                        .update()
                == 1;
    }

    public Optional<Row> findByOrder(UUID companyId, UUID orderId) {
        return jdbc.sql("select " + COLUMNS
                        + " from documents.paperwork where company_id = :companyId and order_id = :orderId")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(PaperworkStore::row)
                .optional();
    }

    /** @return {@code false} khi phiên bản đã đổi */
    public boolean update(UUID companyId, Row row, Instant now, @Nullable UUID actorId) {
        return jdbc.sql("""
                        update documents.paperwork
                        set status = :status, driver_id = :driverId, collected_at = :collectedAt,
                            collected_event_id = :collectedEventId, received_at = :receivedAt,
                            received_by = :receivedBy, returned_at = :returnedAt, returned_by = :returnedBy,
                            note = :note, updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id and version = :version""")
                        .param("status", row.status().name())
                        .param("driverId", row.driverId())
                        .param("collectedAt", timestamp(row.collectedAt()))
                        .param("collectedEventId", row.collectedEventId())
                        .param("receivedAt", timestamp(row.receivedAt()))
                        .param("receivedBy", row.receivedBy())
                        .param("returnedAt", timestamp(row.returnedAt()))
                        .param("returnedBy", row.returnedBy())
                        .param("note", row.note())
                        .param("now", Timestamp.from(now))
                        .param("actorId", actorId)
                        .param("companyId", companyId)
                        .param("id", row.id())
                        .param("version", row.version())
                        .update()
                == 1;
    }

    public List<Row> list(UUID companyId, PaperworkFilter filter, int page, int size) {
        return filtered(
                        "select " + COLUMNS + FILTER,
                        " order by created_at, id limit :size offset :offset",
                        companyId,
                        filter)
                .param("size", size)
                .param("offset", (long) page * size)
                .query(PaperworkStore::row)
                .list();
    }

    public long count(UUID companyId, PaperworkFilter filter) {
        return filtered("select count(*)" + FILTER, "", companyId, filter)
                .query(Long.class)
                .single();
    }

    private JdbcClient.StatementSpec filtered(String sql, String tail, UUID companyId, PaperworkFilter filter) {
        var status = filter.status();
        var orderIds = filter.orderIds();
        // danh sách rỗng đã được use case trả sớm, nên in (...) luôn có phần tử
        var spec = jdbc.sql(sql + (orderIds == null ? "" : " and order_id in (:orderIds)") + tail);
        if (orderIds != null) {
            spec = spec.param("orderIds", orderIds);
        }
        return spec.param("companyId", companyId)
                .param("from", timestamp(filter.from()))
                .param("to", timestamp(filter.to()))
                .param("status", status == null ? null : status.name())
                .param("driverId", filter.driverId())
                .param("customerId", filter.customerId());
    }

    private static @Nullable Timestamp timestamp(@Nullable Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
        var value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Row row(ResultSet rs, int n) throws SQLException {
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getObject("order_id", UUID.class),
                rs.getObject("customer_id", UUID.class),
                rs.getObject("driver_id", UUID.class),
                PaperworkStatus.valueOf(rs.getString("status")),
                rs.getBoolean("return_required"),
                instant(rs, "collected_at"),
                rs.getObject("collected_event_id", UUID.class),
                instant(rs, "received_at"),
                rs.getObject("received_by", UUID.class),
                instant(rs, "returned_at"),
                rs.getObject("returned_by", UUID.class),
                rs.getString("note"),
                rs.getLong("version"));
    }
}
