package vn.anlogistics.tms.settlement.infrastructure;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.settlement.domain.DiscrepancyStatus;
import vn.anlogistics.tms.settlement.domain.VersionDiff.FieldChange;
import vn.anlogistics.tms.settlement.domain.VersionDiff.LateChanges;
import vn.anlogistics.tms.shared.PageResult;

/** Sai lệch của kỳ đã chốt ({@code settlement.period_discrepancies}; BR-24, Đ-68). Nơi ghi giữ khoá công ty. */
@Repository
public class PeriodDiscrepancyStore {

    private static final TypeReference<List<FieldChange>> CHANGES = new TypeReference<>() {};

    private static final String COLUMNS =
            "d.id, d.period_id, d.period_version, d.order_id, d.changed_fields::text as changes_json, d.line_checksum,"
                    + " d.detected_at, d.status, d.resolved_by, d.resolved_at, d.note, d.version,"
                    + " p.customer_id, p.period_start, p.period_end, l.data->>'orderCode' as order_code";

    /** Mỗi sai lệch thuộc một kỳ và một dòng bảng kê đã có. */
    private static final String FROM = """
             from settlement.period_discrepancies d
            join settlement.settlement_periods p on p.id = d.period_id
            join settlement.statement_lines l on l.company_id = d.company_id and l.order_id = d.order_id
            """;

    public record DiscrepancyRow(
            UUID id,
            UUID periodId,
            int periodVersion,
            UUID orderId,
            List<FieldChange> changes,
            String lineChecksum,
            Instant detectedAt,
            DiscrepancyStatus status,
            @Nullable UUID resolvedBy,
            @Nullable Instant resolvedAt,
            @Nullable String note,
            long version,
            UUID customerId,
            LocalDate periodStart,
            LocalDate periodEnd,
            String orderCode) {}

    private final JdbcClient jdbc;
    private final JsonMapper json;

    PeriodDiscrepancyStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public Optional<DiscrepancyRow> findOpen(UUID companyId, UUID periodId, UUID orderId) {
        return jdbc.sql("select " + COLUMNS + FROM + """
                        where d.company_id = :companyId and d.period_id = :periodId and d.order_id = :orderId
                          and d.status = 'OPEN'""")
                .param("companyId", companyId)
                .param("periodId", periodId)
                .param("orderId", orderId)
                .query(this::map)
                .optional();
    }

    /** Lần bỏ qua gần nhất của đơn trong đúng phiên bản đã chốt. */
    public Optional<DiscrepancyRow> findLastIgnored(UUID companyId, UUID periodId, int periodVersion, UUID orderId) {
        return jdbc.sql("select " + COLUMNS + FROM + """
                        where d.company_id = :companyId and d.period_id = :periodId and d.order_id = :orderId
                          and d.period_version = :periodVersion and d.status = 'IGNORED'
                        order by d.resolved_at desc, d.id desc
                        limit 1""")
                .param("companyId", companyId)
                .param("periodId", periodId)
                .param("orderId", orderId)
                .param("periodVersion", periodVersion)
                .query(this::map)
                .optional();
    }

    public void insert(
            UUID id,
            UUID companyId,
            UUID periodId,
            int periodVersion,
            UUID orderId,
            UUID sourceEventId,
            String sourceEventType,
            LateChanges late,
            Instant now) {
        jdbc.sql("""
                        insert into settlement.period_discrepancies
                          (id, company_id, created_at, updated_at, period_id, period_version, order_id,
                           source_event_id, source_event_type, changed_fields, line_checksum,
                           detected_at)
                        values (:id, :companyId, :now, :now, :periodId, :periodVersion, :orderId,
                                :sourceEventId, :sourceEventType, cast(:changes as jsonb), :lineChecksum,
                                :now)""")
                .param("id", id)
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("periodId", periodId)
                .param("periodVersion", periodVersion)
                .param("orderId", orderId)
                .param("sourceEventId", sourceEventId)
                .param("sourceEventType", sourceEventType)
                .param("changes", json.writeValueAsString(late.changes()))
                .param("lineChecksum", late.lineChecksum())
                .update();
    }

    public void updateChanges(
            UUID companyId, UUID id, UUID sourceEventId, String sourceEventType, LateChanges late, Instant now) {
        jdbc.sql("""
                        update settlement.period_discrepancies
                        set changed_fields = cast(:changes as jsonb), line_checksum = :lineChecksum, source_event_id = :sourceEventId,
                            source_event_type = :sourceEventType, updated_at = :now, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("changes", json.writeValueAsString(late.changes()))
                .param("lineChecksum", late.lineChecksum())
                .param("sourceEventId", sourceEventId)
                .param("sourceEventType", sourceEventType)
                .param("now", Timestamp.from(now))
                .param("companyId", companyId)
                .param("id", id)
                .update();
    }

    /** Đóng sai lệch vì không còn khác biệt; không có người xử lý. */
    public void resolve(UUID companyId, UUID id, Instant now) {
        jdbc.sql("""
                        update settlement.period_discrepancies
                        set status = 'RESOLVED', resolved_at = :now, updated_at = :now, version = version + 1
                        where company_id = :companyId and id = :id and status = 'OPEN'""")
                .param("now", Timestamp.from(now))
                .param("companyId", companyId)
                .param("id", id)
                .update();
    }

    public Optional<DiscrepancyRow> find(UUID companyId, UUID id) {
        return jdbc.sql("select " + COLUMNS + FROM + " where d.company_id = :companyId and d.id = :id")
                .param("companyId", companyId)
                .param("id", id)
                .query(this::map)
                .optional();
    }

    public PageResult<DiscrepancyRow> list(
            UUID companyId, @Nullable DiscrepancyStatus status, @Nullable UUID periodId, int page, int size) {
        String where = " where d.company_id = :companyId"
                + (status == null ? "" : " and d.status = :status")
                + (periodId == null ? "" : " and d.period_id = :periodId");
        var params = new HashMap<String, Object>();
        params.put("companyId", companyId);
        if (status != null) {
            params.put("status", status.name());
        }
        if (periodId != null) {
            params.put("periodId", periodId);
        }
        long total = jdbc.sql("select count(*) from settlement.period_discrepancies d" + where)
                .params(params)
                .query(Long.class)
                .single();
        params.put("limit", size);
        params.put("offset", (long) page * size);
        var items = jdbc.sql("select " + COLUMNS + FROM + where
                        + " order by d.detected_at desc, d.id desc limit :limit offset :offset")
                .params(params)
                .query(this::map)
                .list();
        return new PageResult<>(items, page, size, total);
    }

    public void ignore(UUID companyId, UUID id, String note, UUID actorId, Instant now) {
        jdbc.sql("""
                        update settlement.period_discrepancies
                        set status = 'IGNORED', note = :note, resolved_by = :actorId, resolved_at = :now,
                            updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("note", note)
                .param("actorId", actorId)
                .param("now", Timestamp.from(now))
                .param("companyId", companyId)
                .param("id", id)
                .update();
    }

    /** Kỳ được mở lại: mọi dòng đã dựng lại nên sai lệch đang mở của kỳ hết hiệu lực. */
    public void resolveOpenOfPeriod(UUID companyId, UUID periodId, UUID actorId, Instant now) {
        jdbc.sql("""
                        update settlement.period_discrepancies
                        set status = 'RESOLVED', resolved_by = :actorId, resolved_at = :now,
                            updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and period_id = :periodId and status = 'OPEN'""")
                .param("actorId", actorId)
                .param("now", Timestamp.from(now))
                .param("companyId", companyId)
                .param("periodId", periodId)
                .update();
    }

    private DiscrepancyRow map(ResultSet rs, int rowNum) throws SQLException {
        Timestamp resolvedAt = rs.getTimestamp("resolved_at");
        return new DiscrepancyRow(
                rs.getObject("id", UUID.class),
                rs.getObject("period_id", UUID.class),
                rs.getInt("period_version"),
                rs.getObject("order_id", UUID.class),
                json.readValue(rs.getString("changes_json"), CHANGES),
                rs.getString("line_checksum"),
                rs.getTimestamp("detected_at").toInstant(),
                DiscrepancyStatus.valueOf(rs.getString("status")),
                rs.getObject("resolved_by", UUID.class),
                resolvedAt == null ? null : resolvedAt.toInstant(),
                rs.getString("note"),
                rs.getLong("version"),
                rs.getObject("customer_id", UUID.class),
                rs.getObject("period_start", LocalDate.class),
                rs.getObject("period_end", LocalDate.class),
                rs.getString("order_code"));
    }
}
