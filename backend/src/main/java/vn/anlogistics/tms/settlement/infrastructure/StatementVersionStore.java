package vn.anlogistics.tms.settlement.infrastructure;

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
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.settlement.domain.ReopenRequestStatus;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodStatus;
import vn.anlogistics.tms.settlement.domain.StatementVersionLine;
import vn.anlogistics.tms.shared.PageResult;

/**
 * Lưu trữ phiên bản bảng kê bất biến ({@code settlement.statement_versions}; chỉ {@code SELECT, INSERT}) và đề nghị mở
 * lại kỳ ({@code settlement.period_reopen_requests}; RPT-02, BR-24, BR-25, Đ-05).
 */
@Repository
public class StatementVersionStore {

    private static final TypeReference<List<StatementVersionLine>> VERSION_LINES = new TypeReference<>() {};

    public record VersionSummaryRow(
            UUID id, UUID periodId, int versionNo, Instant closedAt, UUID closedBy, int lineCount, String checksum) {}

    public record VersionFullRow(
            UUID id,
            UUID periodId,
            int versionNo,
            Instant closedAt,
            UUID closedBy,
            int lineCount,
            String checksum,
            List<StatementVersionLine> lines) {}

    public record ReopenRequestRow(
            UUID id,
            UUID companyId,
            UUID periodId,
            String reasonCode,
            @Nullable String reasonText,
            ReopenRequestStatus status,
            UUID createdBy,
            Instant createdAt,
            @Nullable UUID decidedBy,
            @Nullable Instant decidedAt,
            @Nullable String decisionNote,
            long version) {}

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public StatementVersionStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public boolean markPeriodClosed(
            UUID companyId, UUID periodId, long expectedVersion, int versionNo, Instant now, UUID actorId) {
        return jdbc.sql("""
                                update settlement.settlement_periods
                                set status = 'CLOSED', current_version = :versionNo, updated_at = :now,
                                    updated_by = :actorId, version = version + 1
                                where company_id = :companyId and id = :periodId and version = :expectedVersion""")
                        .param("versionNo", versionNo)
                        .param("now", Timestamp.from(now))
                        .param("actorId", actorId)
                        .param("companyId", companyId)
                        .param("periodId", periodId)
                        .param("expectedVersion", expectedVersion)
                        .update()
                == 1;
    }

    public boolean markPeriodReopenRequested(
            UUID companyId, UUID periodId, long expectedVersion, Instant now, UUID actorId) {
        return jdbc.sql("""
                                update settlement.settlement_periods
                                set status = 'REOPEN_REQUESTED', updated_at = :now, updated_by = :actorId,
                                    version = version + 1
                                where company_id = :companyId and id = :periodId and version = :expectedVersion""")
                        .param("now", Timestamp.from(now))
                        .param("actorId", actorId)
                        .param("companyId", companyId)
                        .param("periodId", periodId)
                        .param("expectedVersion", expectedVersion)
                        .update()
                == 1;
    }

    public void updatePeriodStatus(
            UUID companyId, UUID periodId, SettlementPeriodStatus status, Instant now, UUID actorId) {
        jdbc.sql("""
                        update settlement.settlement_periods
                        set status = :status, updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :periodId""")
                .param("status", status.name())
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .param("companyId", companyId)
                .param("periodId", periodId)
                .update();
    }

    public void insertVersion(
            UUID id,
            UUID companyId,
            UUID periodId,
            int versionNo,
            Instant closedAt,
            UUID closedBy,
            int lineCount,
            String checksum,
            String canonicalLinesJson) {
        jdbc.sql("""
                        insert into settlement.statement_versions
                          (id, company_id, period_id, version_no, closed_at, closed_by, line_count, checksum, lines)
                        values (:id, :companyId, :periodId, :versionNo, :closedAt, :closedBy,
                                :lineCount, :checksum, cast(:lines as jsonb))""")
                .param("id", id)
                .param("companyId", companyId)
                .param("periodId", periodId)
                .param("versionNo", versionNo)
                .param("closedAt", Timestamp.from(closedAt))
                .param("closedBy", closedBy)
                .param("lineCount", lineCount)
                .param("checksum", checksum)
                .param("lines", canonicalLinesJson)
                .update();
    }

    public List<VersionSummaryRow> listVersions(UUID companyId, UUID periodId) {
        return jdbc.sql("""
                        select id, period_id, version_no, closed_at, closed_by, line_count, checksum
                        from settlement.statement_versions
                        where company_id = :companyId and period_id = :periodId
                        order by version_no desc""")
                .param("companyId", companyId)
                .param("periodId", periodId)
                .query(StatementVersionStore::mapSummary)
                .list();
    }

    public Optional<VersionFullRow> findVersionByNo(UUID companyId, UUID periodId, int versionNo) {
        return jdbc.sql("""
                        select id, period_id, version_no, closed_at, closed_by, line_count, checksum,
                               lines::text as lines_json
                        from settlement.statement_versions
                        where company_id = :companyId and period_id = :periodId and version_no = :versionNo""")
                .param("companyId", companyId)
                .param("periodId", periodId)
                .param("versionNo", versionNo)
                .query(this::mapFull)
                .optional();
    }

    public Optional<VersionFullRow> findVersionById(UUID companyId, UUID periodId, UUID versionId) {
        return jdbc.sql("""
                        select id, period_id, version_no, closed_at, closed_by, line_count, checksum,
                               lines::text as lines_json
                        from settlement.statement_versions
                        where company_id = :companyId and period_id = :periodId and id = :id""")
                .param("companyId", companyId)
                .param("periodId", periodId)
                .param("id", versionId)
                .query(this::mapFull)
                .optional();
    }

    public void insertReopenRequest(
            UUID id,
            UUID companyId,
            UUID periodId,
            String reasonCode,
            @Nullable String reasonText,
            UUID createdBy,
            Instant now) {
        jdbc.sql("""
                        insert into settlement.period_reopen_requests
                          (id, company_id, created_at, created_by, updated_at, updated_by, version,
                           period_id, reason_code, reason_text, status)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :periodId, :reasonCode, :reasonText, 'PENDING')""")
                .param("id", id)
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("actor", createdBy)
                .param("periodId", periodId)
                .param("reasonCode", reasonCode)
                .param("reasonText", reasonText)
                .update();
    }

    public Optional<ReopenRequestRow> findReopenRequest(UUID companyId, UUID id) {
        return jdbc.sql("""
                        select id, company_id, period_id, reason_code, reason_text, status,
                               created_by, created_at, decided_by, decided_at, decision_note, version
                        from settlement.period_reopen_requests
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", id)
                .query(StatementVersionStore::mapReopen)
                .optional();
    }

    public Optional<ReopenRequestRow> findReopenRequestForUpdate(UUID companyId, UUID id) {
        return jdbc.sql("""
                        select id, company_id, period_id, reason_code, reason_text, status,
                               created_by, created_at, decided_by, decided_at, decision_note, version
                        from settlement.period_reopen_requests
                        where company_id = :companyId and id = :id
                        for update""")
                .param("companyId", companyId)
                .param("id", id)
                .query(StatementVersionStore::mapReopen)
                .optional();
    }

    public boolean decideReopenRequest(
            UUID companyId,
            UUID id,
            long expectedVersion,
            ReopenRequestStatus status,
            UUID decidedBy,
            Instant decidedAt,
            @Nullable String decisionNote) {
        return jdbc.sql("""
                                update settlement.period_reopen_requests
                                set status = :status, decided_by = :decidedBy, decided_at = :decidedAt,
                                    decision_note = :decisionNote, updated_at = :decidedAt, updated_by = :decidedBy,
                                    version = version + 1
                                where company_id = :companyId and id = :id and version = :expectedVersion""")
                        .param("status", status.name())
                        .param("decidedBy", decidedBy)
                        .param("decidedAt", Timestamp.from(decidedAt))
                        .param("decisionNote", decisionNote)
                        .param("companyId", companyId)
                        .param("id", id)
                        .param("expectedVersion", expectedVersion)
                        .update()
                == 1;
    }

    public PageResult<ReopenRequestRow> listReopenRequests(
            UUID companyId, @Nullable ReopenRequestStatus status, @Nullable UUID periodId, int page, int size) {
        var where = new StringBuilder(" where company_id = :companyId");
        if (status != null) {
            where.append(" and status = :status");
        }
        if (periodId != null) {
            where.append(" and period_id = :periodId");
        }
        var countSpec = jdbc.sql("select count(*) from settlement.period_reopen_requests" + where)
                .param("companyId", companyId);
        if (status != null) {
            countSpec = countSpec.param("status", status.name());
        }
        if (periodId != null) {
            countSpec = countSpec.param("periodId", periodId);
        }
        long total = countSpec.query(Long.class).single();

        var listSpec = jdbc.sql("""
                        select id, company_id, period_id, reason_code, reason_text, status,
                               created_by, created_at, decided_by, decided_at, decision_note, version
                        from settlement.period_reopen_requests""" + where + " order by created_at desc, id desc limit :limit offset :offset")
                .param("companyId", companyId)
                .param("limit", size)
                .param("offset", (long) page * size);
        if (status != null) {
            listSpec = listSpec.param("status", status.name());
        }
        if (periodId != null) {
            listSpec = listSpec.param("periodId", periodId);
        }
        return new PageResult<>(listSpec.query(StatementVersionStore::mapReopen).list(), page, size, total);
    }

    public String serializeVersionLines(List<StatementVersionLine> lines) {
        return json.writeValueAsString(lines);
    }

    private static VersionSummaryRow mapSummary(ResultSet rs, int rowNum) throws SQLException {
        return new VersionSummaryRow(
                rs.getObject("id", UUID.class),
                rs.getObject("period_id", UUID.class),
                rs.getInt("version_no"),
                rs.getTimestamp("closed_at").toInstant(),
                rs.getObject("closed_by", UUID.class),
                rs.getInt("line_count"),
                rs.getString("checksum"));
    }

    private VersionFullRow mapFull(ResultSet rs, int rowNum) throws SQLException {
        return new VersionFullRow(
                rs.getObject("id", UUID.class),
                rs.getObject("period_id", UUID.class),
                rs.getInt("version_no"),
                rs.getTimestamp("closed_at").toInstant(),
                rs.getObject("closed_by", UUID.class),
                rs.getInt("line_count"),
                rs.getString("checksum"),
                json.readValue(rs.getString("lines_json"), VERSION_LINES));
    }

    private static ReopenRequestRow mapReopen(ResultSet rs, int rowNum) throws SQLException {
        Timestamp decidedTs = rs.getTimestamp("decided_at");
        return new ReopenRequestRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("period_id", UUID.class),
                rs.getString("reason_code"),
                rs.getString("reason_text"),
                ReopenRequestStatus.valueOf(rs.getString("status")),
                rs.getObject("created_by", UUID.class),
                rs.getTimestamp("created_at").toInstant(),
                rs.getObject("decided_by", UUID.class),
                decidedTs == null ? null : decidedTs.toInstant(),
                rs.getString("decision_note"),
                rs.getLong("version"));
    }
}
