package vn.anlogistics.tms.dispatch.infrastructure;

import java.math.BigDecimal;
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
import vn.anlogistics.tms.dispatch.domain.CorrectionField;
import vn.anlogistics.tms.dispatch.domain.CorrectionPolicy;
import vn.anlogistics.tms.dispatch.domain.CorrectionStatus;
import vn.anlogistics.tms.shared.PageResult;

/** Lưu trữ {@code dispatch.corrections} (BR-22, Đ-05, Đ-15). */
@Repository
public class CorrectionStore {

    public record Row(
            UUID id,
            UUID companyId,
            UUID tripId,
            String tripCode,
            @Nullable UUID stopId,
            CorrectionField field,
            @Nullable String oldValue,
            String newValue,
            @Nullable BigDecimal deviationPct,
            String reasonCode,
            @Nullable String reasonText,
            CorrectionStatus status,
            UUID createdBy,
            Instant createdAt,
            @Nullable UUID decidedBy,
            @Nullable Instant decidedAt,
            @Nullable String decisionNote,
            long version) {}

    private static final String SELECT = """
            select c.id, c.company_id, c.trip_id, t.code as trip_code, c.stop_id, c.field,
                   c.old_value, c.new_value, c.deviation_pct, c.reason_code, c.reason_text,
                   c.status, c.created_by, c.created_at, c.decided_by, c.decided_at, c.decision_note, c.version
            from dispatch.corrections c
            join dispatch.trips t on t.id = c.trip_id and t.company_id = c.company_id""";

    private final JdbcClient jdbc;

    public CorrectionStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(
            UUID id,
            UUID companyId,
            UUID tripId,
            @Nullable UUID stopId,
            CorrectionField field,
            @Nullable String oldValue,
            String newValue,
            @Nullable BigDecimal deviationPct,
            String reasonCode,
            @Nullable String reasonText,
            CorrectionStatus status,
            UUID createdBy,
            Instant now) {
        jdbc.sql("""
                        insert into dispatch.corrections
                          (id, company_id, created_at, created_by, updated_at, updated_by, version,
                           trip_id, stop_id, field, old_value, new_value, deviation_pct,
                           reason_code, reason_text, status)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :tripId, :stopId, :field, :oldValue, :newValue, :deviationPct,
                                :reasonCode, :reasonText, :status)""")
                .param("id", id)
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("actor", createdBy)
                .param("tripId", tripId)
                .param("stopId", stopId)
                .param("field", field.name())
                .param("oldValue", oldValue)
                .param("newValue", newValue)
                .param("deviationPct", deviationPct, java.sql.Types.NUMERIC)
                .param("reasonCode", reasonCode)
                .param("reasonText", reasonText)
                .param("status", status.name())
                .update();
    }

    public Optional<Row> findById(UUID companyId, UUID id) {
        return jdbc.sql(SELECT + " where c.company_id = :companyId and c.id = :id")
                .param("companyId", companyId)
                .param("id", id)
                .query(CorrectionStore::map)
                .optional();
    }

    public Optional<Row> findByIdForUpdate(UUID companyId, UUID id) {
        return jdbc.sql(SELECT + " where c.company_id = :companyId and c.id = :id for update of c")
                .param("companyId", companyId)
                .param("id", id)
                .query(CorrectionStore::map)
                .optional();
    }

    /** Các lần sửa đang có hiệu lực của chuyến, mới trước theo lúc áp; {@code stopId} trống là các trường cấp chuyến. */
    public List<CorrectionPolicy.AppliedCorrection> findAppliedNewestFirst(
            UUID companyId, UUID tripId, @Nullable UUID stopId) {
        return jdbc.sql("""
                        select field, old_value, decided_by is not null as approved
                        from dispatch.corrections
                        where company_id = :companyId and trip_id = :tripId and status = 'APPLIED'
                          and stop_id is not distinct from cast(:stopId as uuid)
                        order by coalesce(decided_at, created_at) desc, id desc""")
                .param("companyId", companyId)
                .param("tripId", tripId)
                .param("stopId", stopId, java.sql.Types.OTHER)
                .query((rs, n) -> new CorrectionPolicy.AppliedCorrection(
                        CorrectionField.valueOf(rs.getString("field")),
                        rs.getString("old_value"),
                        rs.getBoolean("approved")))
                .list();
    }

    public boolean decide(
            UUID companyId,
            UUID id,
            long version,
            CorrectionStatus status,
            UUID decidedBy,
            Instant decidedAt,
            @Nullable String decisionNote) {
        return jdbc.sql("""
                                update dispatch.corrections
                                set status = :status, decided_by = :decidedBy, decided_at = :decidedAt,
                                    decision_note = :decisionNote, updated_at = :decidedAt, updated_by = :decidedBy,
                                    version = version + 1
                                where company_id = :companyId and id = :id and version = :version""")
                        .param("status", status.name())
                        .param("decidedBy", decidedBy)
                        .param("decidedAt", Timestamp.from(decidedAt))
                        .param("decisionNote", decisionNote)
                        .param("companyId", companyId)
                        .param("id", id)
                        .param("version", version)
                        .update()
                == 1;
    }

    public PageResult<Row> list(
            UUID companyId, @Nullable CorrectionStatus status, @Nullable UUID tripId, int page, int size) {
        var where = new StringBuilder(" where c.company_id = :companyId");
        if (status != null) {
            where.append(" and c.status = :status");
        }
        if (tripId != null) {
            where.append(" and c.trip_id = :tripId");
        }
        var countSpec = jdbc.sql(
                        "select count(*) from dispatch.corrections c join dispatch.trips t on t.id = c.trip_id and t.company_id = c.company_id"
                                + where)
                .param("companyId", companyId);
        if (status != null) {
            countSpec = countSpec.param("status", status.name());
        }
        if (tripId != null) {
            countSpec = countSpec.param("tripId", tripId);
        }
        long total = countSpec.query(Long.class).single();

        var listSpec = jdbc.sql(SELECT + where + " order by c.created_at desc, c.id desc limit :limit offset :offset")
                .param("companyId", companyId)
                .param("limit", size)
                .param("offset", (long) page * size);
        if (status != null) {
            listSpec = listSpec.param("status", status.name());
        }
        if (tripId != null) {
            listSpec = listSpec.param("tripId", tripId);
        }
        return new PageResult<>(listSpec.query(CorrectionStore::map).list(), page, size, total);
    }

    private static Row map(ResultSet rs, int rowNum) throws SQLException {
        Timestamp decidedTs = rs.getTimestamp("decided_at");
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("trip_id", UUID.class),
                rs.getString("trip_code"),
                rs.getObject("stop_id", UUID.class),
                CorrectionField.valueOf(rs.getString("field")),
                rs.getString("old_value"),
                rs.getString("new_value"),
                rs.getBigDecimal("deviation_pct"),
                rs.getString("reason_code"),
                rs.getString("reason_text"),
                CorrectionStatus.valueOf(rs.getString("status")),
                rs.getObject("created_by", UUID.class),
                rs.getTimestamp("created_at").toInstant(),
                rs.getObject("decided_by", UUID.class),
                decidedTs == null ? null : decidedTs.toInstant(),
                rs.getString("decision_note"),
                rs.getLong("version"));
    }
}
