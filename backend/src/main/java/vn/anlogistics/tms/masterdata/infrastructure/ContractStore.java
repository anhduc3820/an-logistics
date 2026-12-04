package vn.anlogistics.tms.masterdata.infrastructure;

import java.sql.Array;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Lưu trữ {@code masterdata.contracts} theo Đ-14 (MDM-05). */
@Component
public class ContractStore {

    public record ContractRow(
            UUID id,
            UUID companyId,
            UUID customerId,
            String code,
            LocalDate validFrom,
            @Nullable LocalDate validTo,
            String periodType,
            short periodAnchorDay,
            String assignmentRule,
            String statementTemplate,
            List<String> fileKeys,
            @Nullable String notes,
            @Nullable Instant archivedAt,
            long version) {}

    private final JdbcClient jdbc;

    public ContractStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<ContractRow> list(UUID companyId, @Nullable UUID customerId, boolean includeArchived) {
        var sql = new StringBuilder("""
                select id, company_id, customer_id, code, valid_from, valid_to, period_type,
                       period_anchor_day, assignment_rule, statement_template, file_keys, notes,
                       archived_at, version
                from masterdata.contracts
                where company_id = :companyId""");
        if (customerId != null) {
            sql.append(" and customer_id = :customerId");
        }
        if (!includeArchived) {
            sql.append(" and archived_at is null");
        }
        sql.append(" order by valid_from desc, code asc");
        var spec = jdbc.sql(sql.toString()).param("companyId", companyId);
        if (customerId != null) {
            spec = spec.param("customerId", customerId);
        }
        return spec.query(ContractStore::mapRow).list();
    }

    public Optional<ContractRow> findById(UUID companyId, UUID id) {
        return jdbc.sql("""
                        select id, company_id, customer_id, code, valid_from, valid_to, period_type,
                               period_anchor_day, assignment_rule, statement_template, file_keys, notes,
                               archived_at, version
                        from masterdata.contracts
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", id)
                .query(ContractStore::mapRow)
                .optional();
    }

    public boolean codeExists(UUID companyId, String code, @Nullable UUID excludeId) {
        if (excludeId == null) {
            return jdbc.sql("select exists(select 1 from masterdata.contracts where company_id = :c and code = :code)")
                    .param("c", companyId)
                    .param("code", code)
                    .query(Boolean.class)
                    .single();
        }
        return jdbc.sql("""
                        select exists(select 1 from masterdata.contracts
                                      where company_id = :c and code = :code and id <> :exclude)""")
                .param("c", companyId)
                .param("code", code)
                .param("exclude", excludeId)
                .query(Boolean.class)
                .single();
    }

    public void insert(ContractRow c, Instant now, UUID actorId) {
        jdbc.sql("""
                        insert into masterdata.contracts
                            (id, company_id, created_at, created_by, updated_at, updated_by, version,
                             customer_id, code, valid_from, valid_to, period_type, period_anchor_day,
                             assignment_rule, statement_template, file_keys, notes)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :customerId, :code, :validFrom, :validTo, :periodType, :anchorDay,
                                :assignmentRule, :template, :fileKeys, :notes)""")
                .param("id", c.id())
                .param("companyId", c.companyId())
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("customerId", c.customerId())
                .param("code", c.code())
                .param("validFrom", Date.valueOf(c.validFrom()))
                .param("validTo", c.validTo() == null ? null : Date.valueOf(c.validTo()))
                .param("periodType", c.periodType())
                .param("anchorDay", c.periodAnchorDay())
                .param("assignmentRule", c.assignmentRule())
                .param("template", c.statementTemplate())
                .param("fileKeys", c.fileKeys().toArray(String[]::new))
                .param("notes", c.notes())
                .update();
    }

    public int update(ContractRow c, long expectedVersion, Instant now, UUID actorId) {
        return jdbc.sql("""
                        update masterdata.contracts
                        set code = :code,
                            valid_from = :validFrom,
                            valid_to = :validTo,
                            period_type = :periodType,
                            period_anchor_day = :anchorDay,
                            assignment_rule = :assignmentRule,
                            statement_template = :template,
                            file_keys = :fileKeys,
                            notes = :notes,
                            archived_at = :archivedAt,
                            updated_at = :now,
                            updated_by = :actor,
                            version = version + 1
                        where company_id = :companyId and id = :id and version = :version""")
                .param("code", c.code())
                .param("validFrom", Date.valueOf(c.validFrom()))
                .param("validTo", c.validTo() == null ? null : Date.valueOf(c.validTo()))
                .param("periodType", c.periodType())
                .param("anchorDay", c.periodAnchorDay())
                .param("assignmentRule", c.assignmentRule())
                .param("template", c.statementTemplate())
                .param("fileKeys", c.fileKeys().toArray(String[]::new))
                .param("notes", c.notes())
                .param("archivedAt", c.archivedAt() == null ? null : Timestamp.from(c.archivedAt()))
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("companyId", c.companyId())
                .param("id", c.id())
                .param("version", expectedVersion)
                .update();
    }

    private static ContractRow mapRow(java.sql.ResultSet rs, int rowNum) throws SQLException {
        Array filesArr = rs.getArray("file_keys");
        List<String> files = filesArr == null ? List.of() : Arrays.asList((String[]) filesArr.getArray());
        var validToDate = rs.getDate("valid_to");
        return new ContractRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("customer_id", UUID.class),
                rs.getString("code"),
                rs.getDate("valid_from").toLocalDate(),
                validToDate == null ? null : validToDate.toLocalDate(),
                rs.getString("period_type"),
                rs.getShort("period_anchor_day"),
                rs.getString("assignment_rule"),
                rs.getString("statement_template"),
                List.copyOf(files),
                rs.getString("notes"),
                Optional.ofNullable(rs.getTimestamp("archived_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getLong("version"));
    }
}
