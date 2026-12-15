package vn.anlogistics.tms.settings.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.settings.SettingKey;

/**
 * Đọc/ghi {@code settings.settings} và {@code settings.reason_codes} có cache Redis ({@code settings},
 * {@code reason-codes}) dùng khoá {@link vn.anlogistics.tms.shared.CacheKeys#company(UUID, String)}; không cache
 * {@code null} (P04-T04, báo cáo công nghệ § 2.7).
 */
@Component
public class SettingsStore {

    public record SettingRow(String key, Object value, long version) {}

    public record ReasonCodeRow(
            UUID id,
            String groupCode,
            String code,
            String label,
            boolean requiresPhoto,
            boolean requiresNote,
            short sortOrder,
            @Nullable Instant archivedAt,
            long version) {}

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public SettingsStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Cacheable(
            cacheNames = "settings",
            key = "T(vn.anlogistics.tms.shared.CacheKeys).company(#companyId, #key)",
            unless = "#result == null")
    public @Nullable String findRawJson(UUID companyId, String key) {
        return jdbc.sql("select value::text from settings.settings where company_id = :companyId and key = :key")
                .param("companyId", companyId)
                .param("key", key)
                .query(String.class)
                .optional()
                .orElse(null);
    }

    public Map<String, SettingRow> findAllByCompany(UUID companyId) {
        var rows = jdbc.sql("""
                        select key, value::text as value_json, version
                        from settings.settings
                        where company_id = :companyId""")
                .param("companyId", companyId)
                .query((rs, rowNum) -> {
                    var k = rs.getString("key");
                    var raw = rs.getString("value_json");
                    var val = decodeValue(k, raw);
                    return new SettingRow(k, val, rs.getLong("version"));
                })
                .list();
        return rows.stream().collect(Collectors.toMap(SettingRow::key, r -> r));
    }

    @CacheEvict(cacheNames = "settings", key = "T(vn.anlogistics.tms.shared.CacheKeys).company(#companyId, #key)")
    public void upsertSetting(UUID companyId, String key, Object value, Instant now, UUID actorUserId) {
        var jsonValue = json.writeValueAsString(value);
        jdbc.sql("""
                        insert into settings.settings
                            (company_id, created_at, created_by, updated_at, updated_by, version, key, value)
                        values (:companyId, :now, :actor, :now, :actor, 0, :key, cast(:val as jsonb))
                        on conflict (company_id, key) do update
                        set value = excluded.value,
                            updated_at = excluded.updated_at,
                            updated_by = excluded.updated_by,
                            version = settings.settings.version + 1""")
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("actor", actorUserId)
                .param("key", key)
                .param("val", jsonValue)
                .update();
    }

    @Cacheable(
            cacheNames = "reason-codes",
            key = "T(vn.anlogistics.tms.shared.CacheKeys).company(#companyId, #groupCode == null ? 'ALL' : #groupCode)",
            unless = "#result == null")
    public List<ReasonCodeRow> listReasonCodes(UUID companyId, @Nullable String groupCode) {
        if (groupCode == null || groupCode.isBlank()) {
            return jdbc.sql("""
                            select id, group_code, code, label, requires_photo, requires_note,
                                   sort_order, archived_at, version
                            from settings.reason_codes
                            where company_id = :companyId
                            order by group_code asc, sort_order asc, code asc""")
                    .param("companyId", companyId)
                    .query(SettingsStore::mapReason)
                    .list();
        }
        return jdbc.sql("""
                        select id, group_code, code, label, requires_photo, requires_note,
                               sort_order, archived_at, version
                        from settings.reason_codes
                        where company_id = :companyId and group_code = :groupCode
                        order by sort_order asc, code asc""")
                .param("companyId", companyId)
                .param("groupCode", groupCode)
                .query(SettingsStore::mapReason)
                .list();
    }

    public Optional<ReasonCodeRow> findReasonCode(UUID companyId, UUID id) {
        return jdbc.sql("""
                        select id, group_code, code, label, requires_photo, requires_note,
                               sort_order, archived_at, version
                        from settings.reason_codes
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", id)
                .query(SettingsStore::mapReason)
                .optional();
    }

    public boolean reasonCodeExists(UUID companyId, String groupCode, String code) {
        return jdbc.sql("""
                        select exists(
                            select 1 from settings.reason_codes
                            where company_id = :companyId and group_code = :groupCode and code = :code)""")
                .param("companyId", companyId)
                .param("groupCode", groupCode)
                .param("code", code)
                .query(Boolean.class)
                .single();
    }

    @CacheEvict(cacheNames = "reason-codes", allEntries = true)
    public void insertReasonCode(
            UUID id,
            UUID companyId,
            String groupCode,
            String code,
            String label,
            boolean requiresPhoto,
            boolean requiresNote,
            short sortOrder,
            Instant now,
            UUID actorUserId) {
        jdbc.sql("""
                        insert into settings.reason_codes
                            (id, company_id, created_at, created_by, updated_at, updated_by, version,
                             group_code, code, label, requires_photo, requires_note, sort_order)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :groupCode, :code, :label, :requiresPhoto, :requiresNote, :sortOrder)""")
                .param("id", id)
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("actor", actorUserId)
                .param("groupCode", groupCode)
                .param("code", code)
                .param("label", label)
                .param("requiresPhoto", requiresPhoto)
                .param("requiresNote", requiresNote)
                .param("sortOrder", sortOrder)
                .update();
    }

    @CacheEvict(cacheNames = "reason-codes", allEntries = true)
    public int updateReasonCode(
            UUID companyId,
            UUID id,
            String label,
            boolean requiresPhoto,
            boolean requiresNote,
            short sortOrder,
            @Nullable Instant archivedAt,
            long expectedVersion,
            Instant now,
            UUID actorUserId) {
        return jdbc.sql("""
                        update settings.reason_codes
                        set label = :label,
                            requires_photo = :requiresPhoto,
                            requires_note = :requiresNote,
                            sort_order = :sortOrder,
                            archived_at = :archivedAt,
                            updated_at = :now,
                            updated_by = :actor,
                            version = version + 1
                        where company_id = :companyId and id = :id and version = :version""")
                .param("label", label)
                .param("requiresPhoto", requiresPhoto)
                .param("requiresNote", requiresNote)
                .param("sortOrder", sortOrder)
                .param("archivedAt", archivedAt == null ? null : Timestamp.from(archivedAt))
                .param("now", Timestamp.from(now))
                .param("actor", actorUserId)
                .param("companyId", companyId)
                .param("id", id)
                .param("version", expectedVersion)
                .update();
    }

    public Object decodeValue(String key, String rawJson) {
        var meta = SettingKey.find(key).orElse(null);
        if (meta == null) {
            return json.readValue(rawJson, Object.class);
        }
        return switch (meta.type()) {
            case INTEGER -> json.readValue(rawJson, Integer.class);
            case BOOLEAN -> json.readValue(rawJson, Boolean.class);
            case STRING, ENUM -> json.readValue(rawJson, String.class);
            case INTEGER_LIST -> {
                List<?> raw = json.readValue(rawJson, List.class);
                yield raw.stream().map(v -> ((Number) v).intValue()).toList();
            }
            case UUID_LIST -> {
                List<?> raw = json.readValue(rawJson, List.class);
                yield raw.stream().map(Object::toString).toList();
            }
            case OBJECT_LIST -> json.readValue(rawJson, List.class);
        };
    }

    private static ReasonCodeRow mapReason(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new ReasonCodeRow(
                rs.getObject("id", UUID.class),
                rs.getString("group_code"),
                rs.getString("code"),
                rs.getString("label"),
                rs.getBoolean("requires_photo"),
                rs.getBoolean("requires_note"),
                rs.getShort("sort_order"),
                Optional.ofNullable(rs.getTimestamp("archived_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getLong("version"));
    }
}
