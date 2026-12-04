package vn.anlogistics.tms.fleet.infrastructure;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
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
public class DriverLeaveStore {

    private final NamedParameterJdbcTemplate jdbc;
    private final IdGenerator ids;
    private final Clock clock;

    public DriverLeaveStore(NamedParameterJdbcTemplate jdbc, IdGenerator ids, Clock clock) {
        this.jdbc = jdbc;
        this.ids = ids;
        this.clock = clock;
    }

    public record Row(
            UUID id,
            UUID companyId,
            UUID driverId,
            LocalDate fromDate,
            LocalDate toDate,
            @Nullable String note,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public List<Row> listByDriver(UUID companyId, UUID driverId) {
        return jdbc.query(
                """
                select id, company_id, driver_id, from_date, to_date, note, created_at, updated_at, version
                from fleet.driver_leaves
                where company_id = :companyId and driver_id = :driverId
                order by from_date desc
                """,
                new MapSqlParameterSource().addValue("companyId", companyId).addValue("driverId", driverId),
                this::mapRow);
    }

    public Optional<Row> findById(UUID companyId, UUID driverId, UUID id) {
        var rows = jdbc.query(
                """
                select id, company_id, driver_id, from_date, to_date, note, created_at, updated_at, version
                from fleet.driver_leaves
                where company_id = :companyId and driver_id = :driverId and id = :id
                """,
                new MapSqlParameterSource()
                        .addValue("companyId", companyId)
                        .addValue("driverId", driverId)
                        .addValue("id", id),
                this::mapRow);
        return rows.stream().findFirst();
    }

    public boolean hasOverlappingLeave(UUID companyId, UUID driverId, LocalDate fromDate, LocalDate toDate) {
        Boolean exists = jdbc.queryForObject(
                """
                select exists(
                    select 1 from fleet.driver_leaves
                    where company_id = :companyId
                      and driver_id = :driverId
                      and from_date <= :toDate
                      and to_date >= :fromDate
                )
                """,
                new MapSqlParameterSource()
                        .addValue("companyId", companyId)
                        .addValue("driverId", driverId)
                        .addValue("fromDate", Date.valueOf(fromDate))
                        .addValue("toDate", Date.valueOf(toDate)),
                Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    public Row create(
            UUID companyId,
            UUID driverId,
            UUID actorUserId,
            LocalDate fromDate,
            LocalDate toDate,
            @Nullable String note) {
        var id = ids.newId();
        var now = clock.instant();
        jdbc.update(
                """
                insert into fleet.driver_leaves (
                    id, company_id, driver_id, from_date, to_date, note,
                    created_at, created_by, updated_at, updated_by, version
                ) values (
                    :id, :companyId, :driverId, :fromDate, :toDate, :note,
                    :now, :actor, :now, :actor, 0
                )
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("companyId", companyId)
                        .addValue("driverId", driverId)
                        .addValue("fromDate", Date.valueOf(fromDate))
                        .addValue("toDate", Date.valueOf(toDate))
                        .addValue("note", note)
                        .addValue("now", java.sql.Timestamp.from(now))
                        .addValue("actor", actorUserId));
        return findById(companyId, driverId, id).orElseThrow();
    }

    public Row update(
            UUID companyId,
            UUID driverId,
            UUID id,
            UUID actorUserId,
            LocalDate fromDate,
            LocalDate toDate,
            @Nullable String note,
            long version) {
        if (findById(companyId, driverId, id).isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }
        var now = clock.instant();
        var updated = jdbc.update(
                """
                update fleet.driver_leaves
                set from_date = :fromDate,
                    to_date = :toDate,
                    note = :note,
                    updated_at = :now,
                    updated_by = :actor,
                    version = version + 1
                where company_id = :companyId and driver_id = :driverId and id = :id and version = :version
                """,
                new MapSqlParameterSource()
                        .addValue("fromDate", Date.valueOf(fromDate))
                        .addValue("toDate", Date.valueOf(toDate))
                        .addValue("note", note)
                        .addValue("now", java.sql.Timestamp.from(now))
                        .addValue("actor", actorUserId)
                        .addValue("companyId", companyId)
                        .addValue("driverId", driverId)
                        .addValue("id", id)
                        .addValue("version", version));
        if (updated == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        return findById(companyId, driverId, id).orElseThrow();
    }

    private Row mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("driver_id", UUID.class),
                rs.getDate("from_date").toLocalDate(),
                rs.getDate("to_date").toLocalDate(),
                rs.getString("note"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }
}
