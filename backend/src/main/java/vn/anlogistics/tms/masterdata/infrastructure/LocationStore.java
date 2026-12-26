package vn.anlogistics.tms.masterdata.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.LikePattern;
import vn.anlogistics.tms.shared.PageResult;

/** Lưu trữ {@code masterdata.locations} với PostGIS {@code geography(Point, 4326)} (MDM-06, Đ-14). */
@Component
public class LocationStore {

    public record LocationRow(
            UUID id,
            UUID companyId,
            @Nullable UUID partyId,
            String name,
            String addressText,
            double lat,
            double lng,
            @Nullable Integer geofenceRadiusM,
            @Nullable String receivingHoursJson,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable String accessNote,
            @Nullable String geocodeProvider,
            @Nullable Instant geocodedAt,
            @Nullable Instant archivedAt,
            long version) {}

    private final JdbcClient jdbc;

    public LocationStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PageResult<LocationRow> list(
            UUID companyId,
            @Nullable UUID partyId,
            @Nullable String search,
            boolean includeArchived,
            int page,
            int size) {
        int clampedSize = Math.min(Math.max(size, 1), 200);
        int clampedPage = Math.max(page, 0);
        var where = new StringBuilder("where company_id = :companyId");
        if (partyId != null) {
            where.append(" and party_id = :partyId");
        }
        if (!includeArchived) {
            where.append(" and archived_at is null");
        }
        if (search != null && !search.isBlank()) {
            where.append(" and (name ilike :q or address_text ilike :q)");
        }

        var countSpec =
                jdbc.sql("select count(*) from masterdata.locations " + where).param("companyId", companyId);
        var itemsSpec = jdbc.sql("""
                        select id, company_id, party_id, name, address_text,
                               ST_Y(geo::geometry) as lat, ST_X(geo::geometry) as lng,
                               geofence_radius_m, receiving_hours::text as receiving_hours_json,
                               contact_name, contact_phone, access_note, geocode_provider, geocoded_at,
                               archived_at, version
                        from masterdata.locations
                        """ + " " + where + " order by name asc limit :limit offset :offset")
                .param("companyId", companyId)
                .param("limit", clampedSize)
                .param("offset", (long) clampedPage * clampedSize);
        if (partyId != null) {
            countSpec = countSpec.param("partyId", partyId);
            itemsSpec = itemsSpec.param("partyId", partyId);
        }
        if (search != null && !search.isBlank()) {
            var q = LikePattern.contains(search);
            countSpec = countSpec.param("q", q);
            itemsSpec = itemsSpec.param("q", q);
        }
        long total = countSpec.query(Long.class).single();
        var items = itemsSpec.query(LocationStore::mapRow).list();
        return new PageResult<>(items, clampedPage, clampedSize, total);
    }

    public Optional<LocationRow> findById(UUID companyId, UUID id) {
        return jdbc.sql("""
                        select id, company_id, party_id, name, address_text,
                               ST_Y(geo::geometry) as lat, ST_X(geo::geometry) as lng,
                               geofence_radius_m, receiving_hours::text as receiving_hours_json,
                               contact_name, contact_phone, access_note, geocode_provider, geocoded_at,
                               archived_at, version
                        from masterdata.locations
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", id)
                .query(LocationStore::mapRow)
                .optional();
    }

    public void insert(LocationRow l, Instant now, UUID actorId) {
        jdbc.sql("""
                        insert into masterdata.locations
                            (id, company_id, created_at, created_by, updated_at, updated_by, version,
                             party_id, name, address_text, geo, geofence_radius_m, receiving_hours,
                             contact_name, contact_phone, access_note, geocode_provider, geocoded_at)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :partyId, :name, :addressText,
                                ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,
                                :radius, cast(:receivingHours as jsonb),
                                :contactName, :contactPhone, :accessNote, :provider, :geocodedAt)""")
                .param("id", l.id())
                .param("companyId", l.companyId())
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("partyId", l.partyId())
                .param("name", l.name())
                .param("addressText", l.addressText())
                .param("lng", l.lng())
                .param("lat", l.lat())
                .param("radius", l.geofenceRadiusM())
                .param("receivingHours", l.receivingHoursJson())
                .param("contactName", l.contactName())
                .param("contactPhone", l.contactPhone())
                .param("accessNote", l.accessNote())
                .param("provider", l.geocodeProvider())
                .param("geocodedAt", l.geocodedAt() == null ? null : Timestamp.from(l.geocodedAt()))
                .update();
    }

    public int update(LocationRow l, long expectedVersion, Instant now, UUID actorId) {
        return jdbc.sql("""
                        update masterdata.locations
                        set party_id = :partyId,
                            name = :name,
                            address_text = :addressText,
                            geo = ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,
                            geofence_radius_m = :radius,
                            receiving_hours = cast(:receivingHours as jsonb),
                            contact_name = :contactName,
                            contact_phone = :contactPhone,
                            access_note = :accessNote,
                            geocode_provider = :provider,
                            geocoded_at = :geocodedAt,
                            archived_at = :archivedAt,
                            updated_at = :now,
                            updated_by = :actor,
                            version = version + 1
                        where company_id = :companyId and id = :id and version = :version""")
                .param("partyId", l.partyId())
                .param("name", l.name())
                .param("addressText", l.addressText())
                .param("lng", l.lng())
                .param("lat", l.lat())
                .param("radius", l.geofenceRadiusM())
                .param("receivingHours", l.receivingHoursJson())
                .param("contactName", l.contactName())
                .param("contactPhone", l.contactPhone())
                .param("accessNote", l.accessNote())
                .param("provider", l.geocodeProvider())
                .param("geocodedAt", l.geocodedAt() == null ? null : Timestamp.from(l.geocodedAt()))
                .param("archivedAt", l.archivedAt() == null ? null : Timestamp.from(l.archivedAt()))
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("companyId", l.companyId())
                .param("id", l.id())
                .param("version", expectedVersion)
                .update();
    }

    private static LocationRow mapRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        Integer radius = rs.getObject("geofence_radius_m") == null ? null : rs.getInt("geofence_radius_m");
        return new LocationRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("party_id", UUID.class),
                rs.getString("name"),
                rs.getString("address_text"),
                rs.getDouble("lat"),
                rs.getDouble("lng"),
                radius,
                rs.getString("receiving_hours_json"),
                rs.getString("contact_name"),
                rs.getString("contact_phone"),
                rs.getString("access_note"),
                rs.getString("geocode_provider"),
                Optional.ofNullable(rs.getTimestamp("geocoded_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                Optional.ofNullable(rs.getTimestamp("archived_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getLong("version"));
    }
}
