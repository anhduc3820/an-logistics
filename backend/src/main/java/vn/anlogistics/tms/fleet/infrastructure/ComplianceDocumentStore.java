package vn.anlogistics.tms.fleet.infrastructure;

import java.sql.Array;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;

@Repository
public class ComplianceDocumentStore {

    private final NamedParameterJdbcTemplate jdbc;
    private final IdGenerator ids;
    private final Clock clock;

    public ComplianceDocumentStore(NamedParameterJdbcTemplate jdbc, IdGenerator ids, Clock clock) {
        this.jdbc = jdbc;
        this.ids = ids;
        this.clock = clock;
    }

    public record Row(
            UUID id,
            UUID companyId,
            String ownerType,
            UUID ownerId,
            String docType,
            @Nullable String docNo,
            @Nullable LocalDate issuedOn,
            @Nullable LocalDate expiresOn,
            List<String> licenseClasses,
            @Nullable String licenseScheme,
            List<String> photoKeys,
            @Nullable Short lastReminderDays,
            @Nullable Instant archivedAt,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record CreateInput(
            String ownerType,
            UUID ownerId,
            String docType,
            @Nullable String docNo,
            @Nullable LocalDate issuedOn,
            @Nullable LocalDate expiresOn,
            List<String> licenseClasses,
            @Nullable String licenseScheme,
            List<String> photoKeys) {}

    public record UpdateInput(
            @Nullable String docNo,
            @Nullable LocalDate issuedOn,
            @Nullable LocalDate expiresOn,
            List<String> licenseClasses,
            @Nullable String licenseScheme,
            List<String> photoKeys,
            boolean archived,
            long version) {}

    /**
     * Một giấy tờ còn theo dõi hạn.
     *
     * @param plate biển số, {@code null} với giấy tờ của tài xế
     * @param driverUserId tài khoản tài xế, {@code null} với giấy tờ của xe
     */
    public record Expiring(
            UUID id,
            UUID companyId,
            String ownerType,
            UUID ownerId,
            String docTypeName,
            LocalDate expiresOn,
            @Nullable Integer lastReminderDays,
            @Nullable String plate,
            @Nullable UUID driverUserId,
            String docType) {}

    /**
     * Giấy tờ hết hạn đến {@code until} của xe và tài xế chưa lưu trữ. Bản đã có bản cùng loại hạn xa hơn thì không
     * còn theo dõi.
     *
     * @param companyId {@code null} để việc nền quét mọi công ty
     */
    public List<Expiring> findExpiring(@Nullable UUID companyId, LocalDate until) {
        return jdbc.query(
                """
                select d.id, d.company_id, d.owner_type, d.owner_id, coalesce(t.name, d.doc_type) as type_name,
                       d.expires_on, d.last_reminder_days, v.plate, dr.user_id, d.doc_type
                from fleet.compliance_documents d
                left join fleet.compliance_document_types t
                       on t.company_id = d.company_id and t.code = d.doc_type
                left join fleet.vehicles v
                       on d.owner_type = 'VEHICLE' and v.id = d.owner_id and v.company_id = d.company_id
                          and v.archived_at is null
                left join fleet.drivers dr
                       on d.owner_type = 'DRIVER' and dr.id = d.owner_id and dr.company_id = d.company_id
                          and dr.archived_at is null
                where d.archived_at is null and d.expires_on <= :until
                  and (cast(:companyId as uuid) is null or d.company_id = :companyId)
                  and (v.id is not null or dr.id is not null)
                  and not exists (
                      select 1 from fleet.compliance_documents n
                      where n.company_id = d.company_id and n.owner_type = d.owner_type
                        and n.owner_id = d.owner_id and n.doc_type = d.doc_type and n.archived_at is null
                        and n.id <> d.id and (n.expires_on is null or n.expires_on > d.expires_on))
                order by d.expires_on, d.id
                """,
                new MapSqlParameterSource()
                        .addValue("companyId", companyId, java.sql.Types.OTHER)
                        .addValue("until", Date.valueOf(until)),
                (rs, rowNum) -> new Expiring(
                        rs.getObject("id", UUID.class),
                        rs.getObject("company_id", UUID.class),
                        rs.getString("owner_type"),
                        rs.getObject("owner_id", UUID.class),
                        rs.getString("type_name"),
                        rs.getDate("expires_on").toLocalDate(),
                        rs.getObject("last_reminder_days") == null ? null : rs.getInt("last_reminder_days"),
                        rs.getString("plate"),
                        rs.getObject("user_id", UUID.class),
                        rs.getString("doc_type")));
    }

    /** Ghi mốc đã nhắc; không tăng {@code version} để người đang sửa giấy tờ không bị xung đột. */
    public void markReminded(UUID id, int days) {
        jdbc.update(
                "update fleet.compliance_documents set last_reminder_days = :days where id = :id",
                new MapSqlParameterSource().addValue("id", id).addValue("days", days));
    }

    public List<Row> listByOwner(UUID companyId, String ownerType, UUID ownerId, boolean includeArchived) {
        var sql = new StringBuilder("""
                select id, company_id, owner_type, owner_id, doc_type, doc_no, issued_on, expires_on,
                       license_classes, license_scheme, photo_keys, last_reminder_days,
                       archived_at, created_at, updated_at, version
                from fleet.compliance_documents
                where company_id = :companyId and owner_type = :ownerType and owner_id = :ownerId
                """);
        if (!includeArchived) {
            sql.append(" and archived_at is null");
        }
        sql.append(" order by doc_type, expires_on nulls last, created_at desc");
        return jdbc.query(
                sql.toString(),
                new MapSqlParameterSource()
                        .addValue("companyId", companyId)
                        .addValue("ownerType", ownerType)
                        .addValue("ownerId", ownerId),
                this::mapRow);
    }

    public Optional<Row> findById(UUID companyId, String ownerType, UUID ownerId, UUID id) {
        var rows = jdbc.query(
                """
                select id, company_id, owner_type, owner_id, doc_type, doc_no, issued_on, expires_on,
                       license_classes, license_scheme, photo_keys, last_reminder_days,
                       archived_at, created_at, updated_at, version
                from fleet.compliance_documents
                where company_id = :companyId and owner_type = :ownerType and owner_id = :ownerId and id = :id
                """,
                new MapSqlParameterSource()
                        .addValue("companyId", companyId)
                        .addValue("ownerType", ownerType)
                        .addValue("ownerId", ownerId)
                        .addValue("id", id),
                this::mapRow);
        return rows.stream().findFirst();
    }

    public Row create(UUID companyId, UUID actorUserId, CreateInput input) {
        var id = ids.newId();
        var now = clock.instant();
        jdbc.update(
                """
                insert into fleet.compliance_documents (
                    id, company_id, owner_type, owner_id, doc_type, doc_no, issued_on, expires_on,
                    license_classes, license_scheme, photo_keys,
                    created_at, created_by, updated_at, updated_by, version
                ) values (
                    :id, :companyId, :ownerType, :ownerId, :docType, :docNo, :issuedOn, :expiresOn,
                    :licenseClasses, :licenseScheme, :photoKeys,
                    :now, :actor, :now, :actor, 0
                )
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("companyId", companyId)
                        .addValue("ownerType", input.ownerType())
                        .addValue("ownerId", input.ownerId())
                        .addValue("docType", input.docType())
                        .addValue("docNo", input.docNo())
                        .addValue("issuedOn", input.issuedOn() == null ? null : Date.valueOf(input.issuedOn()))
                        .addValue("expiresOn", input.expiresOn() == null ? null : Date.valueOf(input.expiresOn()))
                        .addValue("licenseClasses", input.licenseClasses().toArray(String[]::new))
                        .addValue("licenseScheme", input.licenseScheme())
                        .addValue("photoKeys", input.photoKeys().toArray(String[]::new))
                        .addValue("now", java.sql.Timestamp.from(now))
                        .addValue("actor", actorUserId));
        return findById(companyId, input.ownerType(), input.ownerId(), id).orElseThrow();
    }

    public Row update(UUID companyId, String ownerType, UUID ownerId, UUID id, UUID actorUserId, UpdateInput input) {
        var existing = findById(companyId, ownerType, ownerId, id)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var now = clock.instant();
        Instant archivedAt = input.archived() ? (existing.archivedAt() != null ? existing.archivedAt() : now) : null;
        var updated = jdbc.update(
                """
                update fleet.compliance_documents
                set doc_no = :docNo,
                    issued_on = :issuedOn,
                    expires_on = :expiresOn,
                    -- gia hạn thì nhắc lại từ đầu (BR-21)
                    last_reminder_days = case when expires_on is distinct from :expiresOn then null
                                              else last_reminder_days end,
                    license_classes = :licenseClasses,
                    license_scheme = :licenseScheme,
                    photo_keys = :photoKeys,
                    archived_at = :archivedAt,
                    updated_at = :now,
                    updated_by = :actor,
                    version = version + 1
                where company_id = :companyId
                  and owner_type = :ownerType
                  and owner_id = :ownerId
                  and id = :id
                  and version = :version
                """,
                new MapSqlParameterSource()
                        .addValue("docNo", input.docNo())
                        .addValue("issuedOn", input.issuedOn() == null ? null : Date.valueOf(input.issuedOn()))
                        .addValue("expiresOn", input.expiresOn() == null ? null : Date.valueOf(input.expiresOn()))
                        .addValue("licenseClasses", input.licenseClasses().toArray(String[]::new))
                        .addValue("licenseScheme", input.licenseScheme())
                        .addValue("photoKeys", input.photoKeys().toArray(String[]::new))
                        .addValue("archivedAt", archivedAt == null ? null : java.sql.Timestamp.from(archivedAt))
                        .addValue("now", java.sql.Timestamp.from(now))
                        .addValue("actor", actorUserId)
                        .addValue("companyId", companyId)
                        .addValue("ownerType", ownerType)
                        .addValue("ownerId", ownerId)
                        .addValue("id", id)
                        .addValue("version", input.version()));
        if (updated == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        return findById(companyId, ownerType, ownerId, id).orElseThrow();
    }

    private Row mapRow(ResultSet rs, int rowNum) throws SQLException {
        var lastReminderObj = rs.getObject("last_reminder_days");
        Short lastReminder = lastReminderObj == null ? null : ((Number) lastReminderObj).shortValue();
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getString("owner_type"),
                rs.getObject("owner_id", UUID.class),
                rs.getString("doc_type"),
                rs.getString("doc_no"),
                toLocalDate(rs.getDate("issued_on")),
                toLocalDate(rs.getDate("expires_on")),
                toStringList(rs.getArray("license_classes")),
                rs.getString("license_scheme"),
                toStringList(rs.getArray("photo_keys")),
                lastReminder,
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

    private static @Nullable LocalDate toLocalDate(@Nullable Date date) {
        return date == null ? null : date.toLocalDate();
    }

    private static @Nullable Instant toInstant(java.sql.@Nullable Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
