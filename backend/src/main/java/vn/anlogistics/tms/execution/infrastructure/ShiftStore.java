package vn.anlogistics.tms.execution.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.execution.domain.ShiftPolicy;
import vn.anlogistics.tms.shared.IdGenerator;

/** Kho dữ liệu bảng {@code execution.shifts} (BR-27, Đ-29). */
@Repository
public class ShiftStore {

    public record ShiftRow(
            UUID id,
            UUID companyId,
            UUID driverUserId,
            Instant startedAt,
            Instant lastActivityAt,
            @Nullable Instant endedAt,
            @Nullable String endReason) {}

    private final JdbcClient jdbc;
    private final IdGenerator ids;

    public ShiftStore(JdbcClient jdbc, IdGenerator ids) {
        this.jdbc = jdbc;
        this.ids = ids;
    }

    public Optional<ShiftRow> findOpenShift(UUID companyId, UUID driverUserId) {
        return jdbc.sql("""
                        select id, company_id, driver_user_id, started_at, last_activity_at, ended_at, end_reason
                        from execution.shifts
                        where company_id = :companyId and driver_user_id = :driverUserId and ended_at is null""")
                .param("companyId", companyId)
                .param("driverUserId", driverUserId)
                .query(this::mapRow)
                .optional();
    }

    public ShiftRow ensureOpenShift(UUID companyId, UUID driverUserId, Instant now) {
        UUID newId = ids.newId();
        jdbc.sql("""
                        insert into execution.shifts (
                            id, company_id, driver_user_id, started_at, last_activity_at,
                            created_at, created_by, updated_at, updated_by
                        ) values (
                            :id, :companyId, :driverUserId, :now, :now,
                            :now, :driverUserId, :now, :driverUserId
                        )
                        on conflict (company_id, driver_user_id) where ended_at is null do nothing""")
                .param("id", newId)
                .param("companyId", companyId)
                .param("driverUserId", driverUserId)
                .param("now", Timestamp.from(now))
                .update();
        return findOpenShift(companyId, driverUserId)
                .orElseThrow(() -> new IllegalStateException("Failed to open shift for driver " + driverUserId));
    }

    public void linkTripToShift(UUID shiftId, UUID tripId, UUID companyId) {
        jdbc.sql("""
                        insert into execution.shift_trips (shift_id, trip_id, company_id)
                        values (:shiftId, :tripId, :companyId)
                        on conflict (shift_id, trip_id) do nothing""")
                .param("shiftId", shiftId)
                .param("tripId", tripId)
                .param("companyId", companyId)
                .update();
    }

    public void touchLastActivity(ShiftRow shift, Instant deviceTime, Instant serverTime, @Nullable UUID actorId) {
        jdbc.sql("""
                        update execution.shifts
                        set last_activity_at = greatest(last_activity_at, :at),
                            updated_at = :now,
                            updated_by = :actorId,
                            version = version + 1
                        where id = :shiftId and ended_at is null""")
                .param("shiftId", shift.id())
                .param("at", Timestamp.from(ShiftPolicy.activityAt(deviceTime, serverTime, shift.startedAt())))
                .param("now", Timestamp.from(serverTime))
                .param("actorId", actorId)
                .update();
    }

    /**
     * @param endedAt giờ kết thúc ca để tính giờ làm
     * @param closedAt lúc thực sự đóng, ghi ở {@code updated_at}
     */
    public boolean closeShift(
            UUID shiftId, Instant endedAt, Instant closedAt, String endReason, @Nullable UUID actorId) {
        int updated = jdbc.sql("""
                        update execution.shifts
                        set ended_at = :endedAt,
                            end_reason = :endReason,
                            updated_at = :closedAt,
                            updated_by = :actorId,
                            version = version + 1
                        where id = :shiftId and ended_at is null""")
                .param("shiftId", shiftId)
                .param("endedAt", Timestamp.from(endedAt))
                .param("closedAt", Timestamp.from(closedAt))
                .param("endReason", endReason)
                .param("actorId", actorId)
                .update();
        return updated == 1;
    }

    public List<ShiftRow> findAllOpenShifts() {
        return jdbc.sql("""
                        select id, company_id, driver_user_id, started_at, last_activity_at, ended_at, end_reason
                        from execution.shifts
                        where ended_at is null
                        order by last_activity_at asc""").query(this::mapRow).list();
    }

    private ShiftRow mapRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        Timestamp endedTs = rs.getTimestamp("ended_at");
        return new ShiftRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("driver_user_id", UUID.class),
                rs.getTimestamp("started_at").toInstant(),
                rs.getTimestamp("last_activity_at").toInstant(),
                endedTs != null ? endedTs.toInstant() : null,
                rs.getString("end_reason"));
    }
}
