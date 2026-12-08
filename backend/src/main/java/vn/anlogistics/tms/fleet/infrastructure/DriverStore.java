package vn.anlogistics.tms.fleet.infrastructure;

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

@Repository
public class DriverStore {

    private final NamedParameterJdbcTemplate jdbc;
    private final IdGenerator ids;
    private final Clock clock;

    public DriverStore(NamedParameterJdbcTemplate jdbc, IdGenerator ids, Clock clock) {
        this.jdbc = jdbc;
        this.ids = ids;
        this.clock = clock;
    }

    public record Row(
            UUID id,
            UUID companyId,
            @Nullable UUID branchId,
            UUID userId,
            @Nullable String employeeCode,
            String status,
            @Nullable String statusNote,
            @Nullable UUID defaultVehicleId,
            @Nullable Instant archivedAt,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record CreateInput(
            @Nullable UUID branchId,
            UUID userId,
            @Nullable String employeeCode,
            @Nullable UUID defaultVehicleId) {}

    public record UpdateInput(
            @Nullable UUID branchId,
            @Nullable String employeeCode,
            String status,
            @Nullable String statusNote,
            @Nullable UUID defaultVehicleId,
            boolean archived,
            long version) {}

    public record PageResult(List<Row> items, long total) {}

    public PageResult list(
            AccessScope scope,
            @Nullable String status,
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
        if (status != null && !status.isBlank()) {
            where.append(" and status = :status");
            params.addValue("status", status.trim());
        }
        Long total = jdbc.queryForObject("select count(*) from fleet.drivers" + where, params, Long.class);
        long count = total == null ? 0L : total;
        if (count == 0) {
            return new PageResult(List.of(), 0);
        }
        params.addValue("limit", size).addValue("offset", (long) page * size);
        var items = jdbc.query(
                """
                select id, company_id, branch_id, user_id, employee_code, status, status_note,
                       default_vehicle_id, archived_at, created_at, updated_at, version
                from fleet.drivers
                """ + where + " order by employee_code nulls last, created_at desc limit :limit offset :offset",
                params,
                this::mapRow);
        return new PageResult(items, count);
    }

    /** Mọi tài xế chưa lưu trữ của công ty, để lập chuyến. */
    public List<Row> listActive(UUID companyId) {
        return jdbc.query("""
                select id, company_id, branch_id, user_id, employee_code, status, status_note,
                       default_vehicle_id, archived_at, created_at, updated_at, version
                from fleet.drivers
                where company_id = :companyId and archived_at is null
                order by employee_code nulls last, created_at
                """, new MapSqlParameterSource("companyId", companyId), this::mapRow);
    }

    public Optional<Row> findById(UUID companyId, UUID id) {
        var rows = jdbc.query(
                """
                select id, company_id, branch_id, user_id, employee_code, status, status_note,
                       default_vehicle_id, archived_at, created_at, updated_at, version
                from fleet.drivers
                where company_id = :companyId and id = :id
                """,
                new MapSqlParameterSource().addValue("companyId", companyId).addValue("id", id),
                this::mapRow);
        return rows.stream().findFirst();
    }

    public Row create(UUID companyId, UUID actorUserId, CreateInput input) {
        var id = ids.newId();
        var now = clock.instant();
        try {
            jdbc.update(
                    """
                    insert into fleet.drivers (
                        id, company_id, branch_id, user_id, employee_code, status, default_vehicle_id,
                        created_at, created_by, updated_at, updated_by, version
                    ) values (
                        :id, :companyId, :branchId, :userId, :employeeCode, 'ACTIVE', :defaultVehicleId,
                        :now, :actor, :now, :actor, 0
                    )
                    """,
                    new MapSqlParameterSource()
                            .addValue("id", id)
                            .addValue("companyId", companyId)
                            .addValue("branchId", input.branchId())
                            .addValue("userId", input.userId())
                            .addValue("employeeCode", input.employeeCode())
                            .addValue("defaultVehicleId", input.defaultVehicleId())
                            .addValue("now", java.sql.Timestamp.from(now))
                            .addValue("actor", actorUserId));
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("userId", "DUPLICATE_DRIVER_USER", "Tài khoản này đã là tài xế")));
        }
        return findById(companyId, id).orElseThrow();
    }

    public Row update(UUID companyId, UUID id, UUID actorUserId, UpdateInput input) {
        var existing = findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var now = clock.instant();
        Instant archivedAt = input.archived() ? (existing.archivedAt() != null ? existing.archivedAt() : now) : null;
        var updated = jdbc.update(
                """
                update fleet.drivers
                set branch_id = :branchId,
                    employee_code = :employeeCode,
                    status = :status,
                    status_note = :statusNote,
                    default_vehicle_id = :defaultVehicleId,
                    archived_at = :archivedAt,
                    updated_at = :now,
                    updated_by = :actor,
                    version = version + 1
                where company_id = :companyId and id = :id and version = :version
                """,
                new MapSqlParameterSource()
                        .addValue("branchId", input.branchId())
                        .addValue("employeeCode", input.employeeCode())
                        .addValue("status", input.status())
                        .addValue("statusNote", input.statusNote())
                        .addValue("defaultVehicleId", input.defaultVehicleId())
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
                rs.getObject("branch_id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getString("employee_code"),
                rs.getString("status"),
                rs.getString("status_note"),
                rs.getObject("default_vehicle_id", UUID.class),
                toInstant(rs.getTimestamp("archived_at")),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }

    private static @Nullable Instant toInstant(java.sql.@Nullable Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
