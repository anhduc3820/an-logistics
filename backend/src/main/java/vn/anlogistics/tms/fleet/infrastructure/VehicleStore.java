package vn.anlogistics.tms.fleet.infrastructure;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.shared.AccessScope;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.LikePattern;

@Repository
public class VehicleStore {

    private final NamedParameterJdbcTemplate jdbc;
    private final IdGenerator ids;
    private final Clock clock;

    public VehicleStore(NamedParameterJdbcTemplate jdbc, IdGenerator ids, Clock clock) {
        this.jdbc = jdbc;
        this.ids = ids;
        this.clock = clock;
    }

    public record Row(
            UUID id,
            UUID companyId,
            @Nullable UUID branchId,
            String plate,
            String plateNormalized,
            String kind,
            UUID vehicleTypeId,
            String ownership,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable UUID defaultDriverId,
            String availability,
            @Nullable String availabilityNote,
            @Nullable Instant archivedAt,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record CreateInput(
            @Nullable UUID branchId,
            String plate,
            String plateNormalized,
            String kind,
            UUID vehicleTypeId,
            String ownership,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable UUID defaultDriverId) {}

    public record UpdateInput(
            @Nullable UUID branchId,
            String plate,
            String plateNormalized,
            UUID vehicleTypeId,
            String ownership,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable UUID defaultDriverId,
            boolean archived,
            long version) {}

    public record PageResult(List<Row> items, long total) {}

    public PageResult list(
            AccessScope scope,
            @Nullable String q,
            @Nullable String kind,
            @Nullable String availability,
            @Nullable UUID branchId,
            boolean includeArchived,
            int page,
            int size) {
        var where = new StringBuilder(" where company_id = :companyId");
        var params = new MapSqlParameterSource("companyId", scope.companyId());
        if (scope.isBranchRestricted()) {
            where.append(" and (branch_id is null or branch_id in (:scopeBranches))");
            params.addValue("scopeBranches", scope.branchIds());
        }
        if (branchId != null) {
            where.append(" and branch_id = :branchId");
            params.addValue("branchId", branchId);
        }
        if (!includeArchived) {
            where.append(" and archived_at is null");
        }
        if (kind != null && !kind.isBlank()) {
            where.append(" and kind = :kind");
            params.addValue("kind", kind.trim());
        }
        if (availability != null && !availability.isBlank()) {
            where.append(" and availability = :availability");
            params.addValue("availability", availability.trim());
        }
        if (q != null && !q.isBlank()) {
            where.append(" and (plate ilike :q or plate_normalized ilike :q)");
            params.addValue("q", LikePattern.contains(q));
        }

        Long total = jdbc.queryForObject("select count(*) from fleet.vehicles" + where, params, Long.class);
        long count = total == null ? 0L : total;
        if (count == 0) {
            return new PageResult(List.of(), 0);
        }
        params.addValue("limit", size).addValue("offset", (long) page * size);
        var items = jdbc.query(
                """
                select id, company_id, branch_id, plate, plate_normalized, kind, vehicle_type_id, ownership,
                       payload_kg, gross_weight_kg, default_driver_id, availability, availability_note,
                       archived_at, created_at, updated_at, version
                from fleet.vehicles
                """ + where + " order by plate_normalized asc limit :limit offset :offset", params, this::mapRow);
        return new PageResult(items, count);
    }

    /** Mọi xe chưa lưu trữ của công ty, để lập chuyến (đội 20–30 xe nên không phân trang). */
    public List<Row> listActive(UUID companyId) {
        return jdbc.query("""
                select id, company_id, branch_id, plate, plate_normalized, kind, vehicle_type_id, ownership,
                       payload_kg, gross_weight_kg, default_driver_id, availability, availability_note,
                       archived_at, created_at, updated_at, version
                from fleet.vehicles
                where company_id = :companyId and archived_at is null
                order by plate_normalized
                """, new MapSqlParameterSource("companyId", companyId), this::mapRow);
    }

    public Optional<Row> findById(UUID companyId, UUID id) {
        var rows = jdbc.query(
                """
                select id, company_id, branch_id, plate, plate_normalized, kind, vehicle_type_id, ownership,
                       payload_kg, gross_weight_kg, default_driver_id, availability, availability_note,
                       archived_at, created_at, updated_at, version
                from fleet.vehicles
                where company_id = :companyId and id = :id
                """,
                new MapSqlParameterSource().addValue("companyId", companyId).addValue("id", id),
                this::mapRow);
        return rows.stream().findFirst();
    }

    public Row create(UUID companyId, UUID actorUserId, CreateInput input) {
        var id = ids.newId();
        var now = clock.instant();
        var params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("companyId", companyId)
                .addValue("branchId", input.branchId())
                .addValue("plate", input.plate())
                .addValue("plateNormalized", input.plateNormalized())
                .addValue("kind", input.kind())
                .addValue("vehicleTypeId", input.vehicleTypeId())
                .addValue("ownership", input.ownership())
                .addValue("payloadKg", input.payloadKg())
                .addValue("grossWeightKg", input.grossWeightKg())
                .addValue("defaultDriverId", input.defaultDriverId())
                .addValue("now", java.sql.Timestamp.from(now))
                .addValue("actor", actorUserId);
        try {
            jdbc.update("""
                    insert into fleet.vehicles (
                        id, company_id, branch_id, plate, plate_normalized, kind, vehicle_type_id, ownership,
                        payload_kg, gross_weight_kg, default_driver_id, availability,
                        created_at, created_by, updated_at, updated_by, version
                    ) values (
                        :id, :companyId, :branchId, :plate, :plateNormalized, :kind, :vehicleTypeId, :ownership,
                        :payloadKg, :grossWeightKg, :defaultDriverId, 'AVAILABLE',
                        :now, :actor, :now, :actor, 0
                    )
                    """, params);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("plate", "DUPLICATE_PLATE", "Biển số xe đã tồn tại")));
        }
        return findById(companyId, id).orElseThrow();
    }

    public Row update(UUID companyId, UUID id, UUID actorUserId, UpdateInput input) {
        var existing = findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var now = clock.instant();
        Instant archivedAt = input.archived() ? (existing.archivedAt() != null ? existing.archivedAt() : now) : null;
        try {
            var updated = jdbc.update(
                    """
                    update fleet.vehicles
                    set branch_id = :branchId,
                        plate = :plate,
                        plate_normalized = :plateNormalized,
                        vehicle_type_id = :vehicleTypeId,
                        ownership = :ownership,
                        payload_kg = :payloadKg,
                        gross_weight_kg = :grossWeightKg,
                        default_driver_id = :defaultDriverId,
                        archived_at = :archivedAt,
                        updated_at = :now,
                        updated_by = :actor,
                        version = version + 1
                    where company_id = :companyId and id = :id and version = :version
                    """,
                    new MapSqlParameterSource()
                            .addValue("branchId", input.branchId())
                            .addValue("plate", input.plate())
                            .addValue("plateNormalized", input.plateNormalized())
                            .addValue("vehicleTypeId", input.vehicleTypeId())
                            .addValue("ownership", input.ownership())
                            .addValue("payloadKg", input.payloadKg())
                            .addValue("grossWeightKg", input.grossWeightKg())
                            .addValue("defaultDriverId", input.defaultDriverId())
                            .addValue("archivedAt", archivedAt == null ? null : java.sql.Timestamp.from(archivedAt))
                            .addValue("now", java.sql.Timestamp.from(now))
                            .addValue("actor", actorUserId)
                            .addValue("companyId", companyId)
                            .addValue("id", id)
                            .addValue("version", input.version()));
            if (updated == 0) {
                throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
            }
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("plate", "DUPLICATE_PLATE", "Biển số xe đã tồn tại")));
        }
        return findById(companyId, id).orElseThrow();
    }

    public Row updateAvailability(
            UUID companyId, UUID id, UUID actorUserId, String availability, @Nullable String note, long version) {
        if (findById(companyId, id).isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }
        var now = clock.instant();
        var updated = jdbc.update(
                """
                update fleet.vehicles
                set availability = :availability,
                    availability_note = :note,
                    updated_at = :now,
                    updated_by = :actor,
                    version = version + 1
                where company_id = :companyId and id = :id and version = :version
                """,
                new MapSqlParameterSource()
                        .addValue("availability", availability)
                        .addValue("note", note)
                        .addValue("now", java.sql.Timestamp.from(now))
                        .addValue("actor", actorUserId)
                        .addValue("companyId", companyId)
                        .addValue("id", id)
                        .addValue("version", version));
        if (updated == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        return findById(companyId, id).orElseThrow();
    }

    private Row mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("branch_id", UUID.class),
                rs.getString("plate"),
                rs.getString("plate_normalized"),
                rs.getString("kind"),
                rs.getObject("vehicle_type_id", UUID.class),
                rs.getString("ownership"),
                rs.getBigDecimal("payload_kg"),
                rs.getBigDecimal("gross_weight_kg"),
                rs.getObject("default_driver_id", UUID.class),
                rs.getString("availability"),
                rs.getString("availability_note"),
                toInstant(rs.getTimestamp("archived_at")),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }

    private static @Nullable Instant toInstant(java.sql.@Nullable Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
