package vn.anlogistics.tms.masterdata.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Lưu trữ {@code masterdata.carriers}, {@code carrier_vehicles}, {@code carrier_drivers} (MDM-07, Đ-14). */
@Component
public class CarrierStore {

    public record CarrierRow(
            UUID id,
            UUID companyId,
            String code,
            String name,
            @Nullable String taxCode,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant archivedAt,
            long version) {}

    public record CarrierVehicleRow(
            UUID id,
            UUID companyId,
            UUID carrierId,
            String plate,
            String plateNormalized,
            @Nullable UUID vehicleTypeId,
            @Nullable Instant archivedAt,
            long version) {}

    public record CarrierDriverRow(
            UUID id,
            UUID companyId,
            UUID carrierId,
            String fullName,
            @Nullable String phone,
            @Nullable Instant archivedAt,
            long version) {}

    private final JdbcClient jdbc;

    public CarrierStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<CarrierRow> list(UUID companyId, boolean includeArchived) {
        var sql = """
                select id, company_id, code, name, tax_code, contact_name, contact_phone, archived_at, version
                from masterdata.carriers
                where company_id = :companyId""" + (includeArchived ? "" : " and archived_at is null") + " order by code asc";
        return jdbc.sql(sql)
                .param("companyId", companyId)
                .query(CarrierStore::mapCarrier)
                .list();
    }

    public Optional<CarrierRow> findById(UUID companyId, UUID id) {
        return jdbc.sql("""
                        select id, company_id, code, name, tax_code, contact_name, contact_phone, archived_at, version
                        from masterdata.carriers
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", id)
                .query(CarrierStore::mapCarrier)
                .optional();
    }

    public boolean codeExists(UUID companyId, String code, @Nullable UUID excludeId) {
        if (excludeId == null) {
            return jdbc.sql("select exists(select 1 from masterdata.carriers where company_id = :c and code = :code)")
                    .param("c", companyId)
                    .param("code", code)
                    .query(Boolean.class)
                    .single();
        }
        return jdbc.sql("""
                        select exists(select 1 from masterdata.carriers
                                      where company_id = :c and code = :code and id <> :exclude)""")
                .param("c", companyId)
                .param("code", code)
                .param("exclude", excludeId)
                .query(Boolean.class)
                .single();
    }

    public void insert(CarrierRow c, Instant now, UUID actorId) {
        jdbc.sql("""
                        insert into masterdata.carriers
                            (id, company_id, created_at, created_by, updated_at, updated_by, version,
                             code, name, tax_code, contact_name, contact_phone)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :code, :name, :taxCode, :contactName, :contactPhone)""")
                .param("id", c.id())
                .param("companyId", c.companyId())
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("code", c.code())
                .param("name", c.name())
                .param("taxCode", c.taxCode())
                .param("contactName", c.contactName())
                .param("contactPhone", c.contactPhone())
                .update();
    }

    public int update(CarrierRow c, long expectedVersion, Instant now, UUID actorId) {
        return jdbc.sql("""
                        update masterdata.carriers
                        set code = :code,
                            name = :name,
                            tax_code = :taxCode,
                            contact_name = :contactName,
                            contact_phone = :contactPhone,
                            archived_at = :archivedAt,
                            updated_at = :now,
                            updated_by = :actor,
                            version = version + 1
                        where company_id = :companyId and id = :id and version = :version""")
                .param("code", c.code())
                .param("name", c.name())
                .param("taxCode", c.taxCode())
                .param("contactName", c.contactName())
                .param("contactPhone", c.contactPhone())
                .param("archivedAt", c.archivedAt() == null ? null : Timestamp.from(c.archivedAt()))
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("companyId", c.companyId())
                .param("id", c.id())
                .param("version", expectedVersion)
                .update();
    }

    public List<CarrierVehicleRow> listVehicles(UUID companyId, UUID carrierId) {
        return jdbc.sql("""
                        select id, company_id, carrier_id, plate, plate_normalized, vehicle_type_id, archived_at, version
                        from masterdata.carrier_vehicles
                        where company_id = :companyId and carrier_id = :carrierId and archived_at is null
                        order by plate asc""")
                .param("companyId", companyId)
                .param("carrierId", carrierId)
                .query(CarrierStore::mapVehicle)
                .list();
    }

    public void insertVehicle(CarrierVehicleRow v, Instant now, UUID actorId) {
        jdbc.sql("""
                        insert into masterdata.carrier_vehicles
                            (id, company_id, created_at, created_by, updated_at, updated_by, version,
                             carrier_id, plate, plate_normalized, vehicle_type_id)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :carrierId, :plate, :plateNorm, :typeId)""")
                .param("id", v.id())
                .param("companyId", v.companyId())
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("carrierId", v.carrierId())
                .param("plate", v.plate())
                .param("plateNorm", v.plateNormalized())
                .param("typeId", v.vehicleTypeId())
                .update();
    }

    public List<CarrierDriverRow> listDrivers(UUID companyId, UUID carrierId) {
        return jdbc.sql("""
                        select id, company_id, carrier_id, full_name, phone, archived_at, version
                        from masterdata.carrier_drivers
                        where company_id = :companyId and carrier_id = :carrierId and archived_at is null
                        order by full_name asc""")
                .param("companyId", companyId)
                .param("carrierId", carrierId)
                .query(CarrierStore::mapDriver)
                .list();
    }

    public void insertDriver(CarrierDriverRow d, Instant now, UUID actorId) {
        jdbc.sql("""
                        insert into masterdata.carrier_drivers
                            (id, company_id, created_at, created_by, updated_at, updated_by, version,
                             carrier_id, full_name, phone)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :carrierId, :fullName, :phone)""")
                .param("id", d.id())
                .param("companyId", d.companyId())
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("carrierId", d.carrierId())
                .param("fullName", d.fullName())
                .param("phone", d.phone())
                .update();
    }

    private static CarrierRow mapCarrier(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new CarrierRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("tax_code"),
                rs.getString("contact_name"),
                rs.getString("contact_phone"),
                Optional.ofNullable(rs.getTimestamp("archived_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getLong("version"));
    }

    private static CarrierVehicleRow mapVehicle(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new CarrierVehicleRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("carrier_id", UUID.class),
                rs.getString("plate"),
                rs.getString("plate_normalized"),
                rs.getObject("vehicle_type_id", UUID.class),
                Optional.ofNullable(rs.getTimestamp("archived_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getLong("version"));
    }

    private static CarrierDriverRow mapDriver(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new CarrierDriverRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("carrier_id", UUID.class),
                rs.getString("full_name"),
                rs.getString("phone"),
                Optional.ofNullable(rs.getTimestamp("archived_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getLong("version"));
    }
}
