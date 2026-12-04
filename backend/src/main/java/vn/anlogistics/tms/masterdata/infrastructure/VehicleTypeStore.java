package vn.anlogistics.tms.masterdata.infrastructure;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Lưu trữ {@code masterdata.vehicle_types} có cache Redis {@code vehicle-types} (MDM-01, báo cáo công nghệ § 2.7). */
@Component
public class VehicleTypeStore {

    public record VehicleTypeRow(
            UUID id,
            UUID companyId,
            String code,
            String name,
            String kind,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Short palletCapacity,
            @Nullable BigDecimal innerLengthM,
            @Nullable BigDecimal innerWidthM,
            @Nullable BigDecimal innerHeightM,
            @Nullable String bodyType,
            List<String> equipment,
            @Nullable Instant archivedAt,
            long version) {}

    private final JdbcClient jdbc;

    public VehicleTypeStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Cacheable(
            cacheNames = "vehicle-types",
            key = "T(vn.anlogistics.tms.shared.CacheKeys).company(#companyId, #includeArchived ? 'ALL' : 'ACTIVE')",
            unless = "#result == null")
    public List<VehicleTypeRow> list(UUID companyId, boolean includeArchived) {
        var sql = """
                select id, company_id, code, name, kind, payload_kg, gross_weight_kg, volume_m3,
                       pallet_capacity, inner_length_m, inner_width_m, inner_height_m, body_type,
                       equipment, archived_at, version
                from masterdata.vehicle_types
                where company_id = :companyId""" + (includeArchived ? "" : " and archived_at is null") + " order by code asc";
        return jdbc.sql(sql)
                .param("companyId", companyId)
                .query(VehicleTypeStore::mapRow)
                .list();
    }

    public Optional<VehicleTypeRow> findById(UUID companyId, UUID id) {
        return jdbc.sql("""
                        select id, company_id, code, name, kind, payload_kg, gross_weight_kg, volume_m3,
                               pallet_capacity, inner_length_m, inner_width_m, inner_height_m, body_type,
                               equipment, archived_at, version
                        from masterdata.vehicle_types
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", id)
                .query(VehicleTypeStore::mapRow)
                .optional();
    }

    public boolean codeExists(UUID companyId, String code, @Nullable UUID excludeId) {
        if (excludeId == null) {
            return jdbc.sql(
                            "select exists(select 1 from masterdata.vehicle_types where company_id = :c and code = :code)")
                    .param("c", companyId)
                    .param("code", code)
                    .query(Boolean.class)
                    .single();
        }
        return jdbc.sql("""
                        select exists(select 1 from masterdata.vehicle_types
                                      where company_id = :c and code = :code and id <> :exclude)""")
                .param("c", companyId)
                .param("code", code)
                .param("exclude", excludeId)
                .query(Boolean.class)
                .single();
    }

    @CacheEvict(cacheNames = "vehicle-types", allEntries = true)
    public void insert(VehicleTypeRow row, Instant now, UUID actorId) {
        jdbc.sql("""
                        insert into masterdata.vehicle_types
                            (id, company_id, created_at, created_by, updated_at, updated_by, version,
                             code, name, kind, payload_kg, gross_weight_kg, volume_m3, pallet_capacity,
                             inner_length_m, inner_width_m, inner_height_m, body_type, equipment)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :code, :name, :kind, :payloadKg, :grossWeightKg, :volumeM3, :palletCapacity,
                                :innerLengthM, :innerWidthM, :innerHeightM, :bodyType, :equipment)""")
                .param("id", row.id())
                .param("companyId", row.companyId())
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("code", row.code())
                .param("name", row.name())
                .param("kind", row.kind())
                .param("payloadKg", row.payloadKg())
                .param("grossWeightKg", row.grossWeightKg())
                .param("volumeM3", row.volumeM3())
                .param("palletCapacity", row.palletCapacity())
                .param("innerLengthM", row.innerLengthM())
                .param("innerWidthM", row.innerWidthM())
                .param("innerHeightM", row.innerHeightM())
                .param("bodyType", row.bodyType())
                .param("equipment", row.equipment().toArray(String[]::new))
                .update();
    }

    @CacheEvict(cacheNames = "vehicle-types", allEntries = true)
    public int update(VehicleTypeRow row, long expectedVersion, Instant now, UUID actorId) {
        return jdbc.sql("""
                        update masterdata.vehicle_types
                        set code = :code,
                            name = :name,
                            kind = :kind,
                            payload_kg = :payloadKg,
                            gross_weight_kg = :grossWeightKg,
                            volume_m3 = :volumeM3,
                            pallet_capacity = :palletCapacity,
                            inner_length_m = :innerLengthM,
                            inner_width_m = :innerWidthM,
                            inner_height_m = :innerHeightM,
                            body_type = :bodyType,
                            equipment = :equipment,
                            archived_at = :archivedAt,
                            updated_at = :now,
                            updated_by = :actor,
                            version = version + 1
                        where company_id = :companyId and id = :id and version = :version""")
                .param("code", row.code())
                .param("name", row.name())
                .param("kind", row.kind())
                .param("payloadKg", row.payloadKg())
                .param("grossWeightKg", row.grossWeightKg())
                .param("volumeM3", row.volumeM3())
                .param("palletCapacity", row.palletCapacity())
                .param("innerLengthM", row.innerLengthM())
                .param("innerWidthM", row.innerWidthM())
                .param("innerHeightM", row.innerHeightM())
                .param("bodyType", row.bodyType())
                .param("equipment", row.equipment().toArray(String[]::new))
                .param("archivedAt", row.archivedAt() == null ? null : Timestamp.from(row.archivedAt()))
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("companyId", row.companyId())
                .param("id", row.id())
                .param("version", expectedVersion)
                .update();
    }

    private static VehicleTypeRow mapRow(java.sql.ResultSet rs, int rowNum) throws SQLException {
        Array eqArr = rs.getArray("equipment");
        List<String> equipment = eqArr == null ? List.of() : Arrays.asList((String[]) eqArr.getArray());
        Short pallet = rs.getObject("pallet_capacity") == null ? null : rs.getShort("pallet_capacity");
        return new VehicleTypeRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("kind"),
                rs.getBigDecimal("payload_kg"),
                rs.getBigDecimal("gross_weight_kg"),
                rs.getBigDecimal("volume_m3"),
                pallet,
                rs.getBigDecimal("inner_length_m"),
                rs.getBigDecimal("inner_width_m"),
                rs.getBigDecimal("inner_height_m"),
                rs.getString("body_type"),
                List.copyOf(equipment),
                Optional.ofNullable(rs.getTimestamp("archived_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getLong("version"));
    }
}
