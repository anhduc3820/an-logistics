package vn.anlogistics.tms.dispatch.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.shared.LockTimeout;

/** Lịch sử gán xe, tài xế của chuyến, và tài nguyên đang bận khi gán (BR-09). Lịch sử chỉ thêm, không sửa. */
@Repository
public class TripAssignmentStore {

    private final JdbcClient jdbc;

    TripAssignmentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @param resources chuyến lúc ghi: xe, rơ-moóc, tài xế được lưu vào lịch sử */
    public void insertAssignment(
            UUID companyId,
            UUID tripId,
            String action,
            TripStore.TripRow resources,
            @Nullable String reasonCode,
            @Nullable String note,
            Instant now,
            @Nullable UUID actorId) {
        insertAssignment(companyId, tripId, action, resources, reasonCode, note, List.of(), now, actorId);
    }

    /** @param acknowledgedWarnings cảnh báo BR-09 điều phối đã xác nhận cho lần gán này */
    public void insertAssignment(
            UUID companyId,
            UUID tripId,
            String action,
            TripStore.TripRow resources,
            @Nullable String reasonCode,
            @Nullable String note,
            List<String> acknowledgedWarnings,
            Instant now,
            @Nullable UUID actorId) {
        jdbc.sql("""
                        insert into dispatch.trip_assignments (
                            company_id, trip_id, action, vehicle_id, trailer_id, driver_id, reason_code, note,
                            acknowledged_warnings, occurred_at, actor_user_id)
                        values (:companyId, :tripId, :action, :vehicleId, :trailerId, :driverId, :reasonCode, :note,
                            string_to_array(:warnings, ','), :now, :actorId)""")
                .param("warnings", String.join(",", acknowledgedWarnings))
                .param("companyId", companyId)
                .param("tripId", tripId)
                .param("action", action)
                .param("vehicleId", resources.vehicleId())
                .param("trailerId", resources.trailerId())
                .param("driverId", resources.driverId())
                .param("reasonCode", reasonCode)
                .param("note", note)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    /** Cảnh báo đã xác nhận ở lần gán gần nhất và ở các lần gửi sau đó của chuyến (Đ-64). */
    public Set<String> acknowledgedWarnings(UUID companyId, UUID tripId) {
        return Set.copyOf(jdbc.sql("""
                        select distinct unnest(a.acknowledged_warnings) from dispatch.trip_assignments a
                        where a.company_id = :companyId and a.trip_id = :tripId
                          and a.action in ('ASSIGNED', 'DISPATCHED')
                          and (a.occurred_at, a.created_at, a.id) >= (
                              select l.occurred_at, l.created_at, l.id from dispatch.trip_assignments l
                              where l.company_id = :companyId and l.trip_id = :tripId and l.action = 'ASSIGNED'
                              order by l.occurred_at desc, l.created_at desc, l.id desc limit 1)""")
                .param("companyId", companyId)
                .param("tripId", tripId)
                .query(String.class)
                .list());
    }

    /**
     * Giữ xe, rơ-moóc, tài xế tới hết giao dịch để hai lần gán song song thấy nhau khi xét trùng lịch (BR-09). Gọi sau
     * khi khoá chuyến và đơn, trước {@link #busyResources}; khoá theo thứ tự mã nên không khoá chéo.
     */
    public void lockResources(UUID companyId, Collection<UUID> resourceIds) {
        jdbc.sql(LockTimeout.SET_FOR_TRANSACTION).query(String.class).single();
        resourceIds.stream()
                .distinct()
                .sorted()
                .forEach(id -> jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
                        .param("key", "dispatch:resource:" + companyId + ":" + id)
                        .query((rs, rowNum) -> Boolean.TRUE)
                        .single());
    }

    /**
     * Xe, rơ-moóc, tài xế đang thuộc chuyến khác chưa kết thúc có giờ dự kiến giao với khoảng đã cho (BR-09
     * {@code SCHEDULE_OVERLAP}).
     */
    public Set<UUID> busyResources(UUID companyId, UUID excludeTripId, Instant from, Instant to) {
        return jdbc
                .sql("""
                        select r.resource_id from dispatch.trips t
                        cross join lateral (values (t.vehicle_id), (t.trailer_id), (t.driver_id)) r(resource_id)
                        where t.company_id = :companyId and t.id <> :tripId
                          and t.status not in ('COMPLETED','CANCELLED')
                          and t.planned_start_at < :to and t.planned_end_at > :from
                          and r.resource_id is not null""")
                .param("companyId", companyId)
                .param("tripId", excludeTripId)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query(UUID.class)
                .list()
                .stream()
                .collect(Collectors.toSet());
    }

    /** Tài xế từng có mặt trong lịch sử gán của chuyến. */
    public List<UUID> assignedDriverIds(UUID companyId, UUID tripId) {
        return jdbc.sql("""
                        select distinct driver_id from dispatch.trip_assignments
                        where company_id = :companyId and trip_id = :tripId and driver_id is not null""")
                .param("companyId", companyId)
                .param("tripId", tripId)
                .query(UUID.class)
                .list();
    }
}
