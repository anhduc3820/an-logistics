package vn.anlogistics.tms.fleet.infrastructure;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;

@Repository
public class ComplianceDocumentTypeStore {

    private final NamedParameterJdbcTemplate jdbc;
    private final IdGenerator ids;
    private final Clock clock;

    public ComplianceDocumentTypeStore(NamedParameterJdbcTemplate jdbc, IdGenerator ids, Clock clock) {
        this.jdbc = jdbc;
        this.ids = ids;
        this.clock = clock;
    }

    public record Row(
            UUID id,
            UUID companyId,
            String code,
            String ownerType,
            String name,
            boolean hasExpiry,
            boolean blocksAssignment,
            List<String> appliesToKinds,
            @Nullable Instant archivedAt,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record CreateInput(
            String code,
            String ownerType,
            String name,
            boolean hasExpiry,
            boolean blocksAssignment,
            List<String> appliesToKinds) {}

    public record UpdateInput(
            String name,
            boolean hasExpiry,
            boolean blocksAssignment,
            List<String> appliesToKinds,
            boolean archived,
            long version) {}

    @Cacheable(
            cacheNames = "compliance-doc-types",
            key = "T(vn.anlogistics.tms.shared.CacheKeys).company(#companyId, 'all')")
    public List<Row> listAll(UUID companyId) {
        return jdbc.query("""
                select id, company_id, code, owner_type, name, has_expiry, blocks_assignment,
                       applies_to_kinds, archived_at, created_at, updated_at, version
                from fleet.compliance_document_types
                where company_id = :companyId
                order by owner_type, code
                """, new MapSqlParameterSource("companyId", companyId), this::mapRow);
    }

    public Optional<Row> findById(UUID companyId, UUID id) {
        var rows = jdbc.query(
                """
                select id, company_id, code, owner_type, name, has_expiry, blocks_assignment,
                       applies_to_kinds, archived_at, created_at, updated_at, version
                from fleet.compliance_document_types
                where company_id = :companyId and id = :id
                """,
                new MapSqlParameterSource().addValue("companyId", companyId).addValue("id", id),
                this::mapRow);
        return rows.stream().findFirst();
    }

    public Optional<Row> findByCode(UUID companyId, String code) {
        var rows = jdbc.query(
                """
                select id, company_id, code, owner_type, name, has_expiry, blocks_assignment,
                       applies_to_kinds, archived_at, created_at, updated_at, version
                from fleet.compliance_document_types
                where company_id = :companyId and code = :code
                """,
                new MapSqlParameterSource().addValue("companyId", companyId).addValue("code", code),
                this::mapRow);
        return rows.stream().findFirst();
    }

    @CacheEvict(
            cacheNames = "compliance-doc-types",
            key = "T(vn.anlogistics.tms.shared.CacheKeys).company(#companyId, 'all')")
    public Row create(UUID companyId, UUID actorUserId, CreateInput input) {
        var id = ids.newId();
        var now = clock.instant();
        var params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("companyId", companyId)
                .addValue("code", input.code())
                .addValue("ownerType", input.ownerType())
                .addValue("name", input.name())
                .addValue("hasExpiry", input.hasExpiry())
                .addValue("blocksAssignment", input.blocksAssignment())
                .addValue("appliesToKinds", input.appliesToKinds().toArray(String[]::new))
                .addValue("now", java.sql.Timestamp.from(now))
                .addValue("actor", actorUserId);
        try {
            jdbc.update("""
                    insert into fleet.compliance_document_types (
                        id, company_id, code, owner_type, name, has_expiry, blocks_assignment,
                        applies_to_kinds, created_at, created_by, updated_at, updated_by, version
                    ) values (
                        :id, :companyId, :code, :ownerType, :name, :hasExpiry, :blocksAssignment,
                        :appliesToKinds, :now, :actor, :now, :actor, 0
                    )
                    """, params);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("code", "DUPLICATE_CODE", "Mã loại giấy tờ đã tồn tại")));
        }
        return findById(companyId, id).orElseThrow();
    }

    @CacheEvict(
            cacheNames = "compliance-doc-types",
            key = "T(vn.anlogistics.tms.shared.CacheKeys).company(#companyId, 'all')")
    public Row update(UUID companyId, UUID id, UUID actorUserId, UpdateInput input) {
        var existing = findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var now = clock.instant();
        Instant archivedAt = input.archived() ? (existing.archivedAt() != null ? existing.archivedAt() : now) : null;
        var updated = jdbc.update(
                """
                update fleet.compliance_document_types
                set name = :name,
                    has_expiry = :hasExpiry,
                    blocks_assignment = :blocksAssignment,
                    applies_to_kinds = :appliesToKinds,
                    archived_at = :archivedAt,
                    updated_at = :now,
                    updated_by = :actor,
                    version = version + 1
                where company_id = :companyId and id = :id and version = :version
                """,
                new MapSqlParameterSource()
                        .addValue("name", input.name())
                        .addValue("hasExpiry", input.hasExpiry())
                        .addValue("blocksAssignment", input.blocksAssignment())
                        .addValue("appliesToKinds", input.appliesToKinds().toArray(String[]::new))
                        .addValue("archivedAt", archivedAt == null ? null : java.sql.Timestamp.from(archivedAt))
                        .addValue("now", java.sql.Timestamp.from(now))
                        .addValue("actor", actorUserId)
                        .addValue("companyId", companyId)
                        .addValue("id", id)
                        .addValue("version", input.version()));
        if (updated == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        return findById(companyId, id).orElseThrow();
    }

    private Row mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getString("code"),
                rs.getString("owner_type"),
                rs.getString("name"),
                rs.getBoolean("has_expiry"),
                rs.getBoolean("blocks_assignment"),
                toStringList(rs.getArray("applies_to_kinds")),
                toInstant(rs.getTimestamp("archived_at")),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }

    private static List<String> toStringList(@Nullable Array sqlArray) throws SQLException {
        if (sqlArray == null) {
            return List.of();
        }
        Object raw = sqlArray.getArray();
        if (raw instanceof String[] arr) {
            return Arrays.asList(arr);
        }
        return List.of();
    }

    private static @Nullable Instant toInstant(java.sql.@Nullable Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
