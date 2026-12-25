package vn.anlogistics.tms.dispatch.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Tìm chuyến và điểm dừng có thể phải cảnh báo, của mọi công ty; nơi gọi lọc theo cài đặt từng công ty (BR-29). */
@Repository
public class TripAlertStore {

    /** Chuyến đang ở trạng thái chờ, chưa có cảnh báo cùng loại cho lần gửi này, dù việc đó đã đóng. */
    public record WaitingTrip(
            UUID companyId, UUID tripId, String tripCode, Instant dispatchedAt, Instant plannedStart) {}

    /** Một việc còn chờ ở điểm mà xe chưa đến. */
    public record WaitingTask(
            UUID companyId, UUID tripId, String tripCode, UUID stopId, int seq, UUID orderId, UUID orderPointId) {}

    private final JdbcClient jdbc;

    TripAlertStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Chuyến chưa được nhận. Chuyến chưa mở xem do {@code TRIP_UNSEEN} báo trước: chỉ báo thêm khi việc đó đã được đóng.
     */
    public List<WaitingTrip> findNotAccepted() {
        return waiting("""
                        t.status = 'DISPATCHED' and not exists (
                            select 1 from dispatch.work_items w
                            where w.trip_id = t.id and w.type = 'TRIP_NOT_ACCEPTED' and w.opened_at >= t.dispatched_at)
                          and not exists (
                            select 1 from dispatch.work_items u
                            where u.trip_id = t.id and u.type = 'TRIP_UNSEEN' and u.status <> 'CLOSED')
                          and (t.first_seen_at is not null or exists (
                            select 1 from dispatch.work_items u
                            where u.trip_id = t.id and u.type = 'TRIP_UNSEEN' and u.opened_at >= t.dispatched_at))""");
    }

    public List<WaitingTrip> findNotStarted() {
        return waiting("""
                        t.status = 'ACCEPTED' and not exists (
                            select 1 from dispatch.work_items w
                            where w.trip_id = t.id and w.type = 'TRIP_NOT_STARTED' and w.opened_at >= t.dispatched_at)""");
    }

    private List<WaitingTrip> waiting(String condition) {
        return jdbc.sql("""
                        select t.company_id, t.id, t.code, t.dispatched_at, t.planned_start_at
                        from dispatch.trips t
                        where t.dispatched_at is not null and t.planned_start_at is not null and\s""" + condition)
                .query((rs, rowNum) -> new WaitingTrip(
                        rs.getObject("company_id", UUID.class),
                        rs.getObject("id", UUID.class),
                        rs.getString("code"),
                        rs.getTimestamp("dispatched_at").toInstant(),
                        rs.getTimestamp("planned_start_at").toInstant()))
                .list();
    }

    /** Chuyến xe công ty đã gửi; chuyến thuê ngoài không có mốc đến cho tới khi nhập bù nên không xét. */
    public List<WaitingTask> findTasksBeforeArrival() {
        return jdbc.sql("""
                        select t.company_id, t.id as trip_id, t.code, s.id as stop_id, s.seq, st.order_id,
                               st.order_point_id
                        from dispatch.trips t
                        join dispatch.stops s on s.trip_id = t.id
                        join dispatch.stop_tasks st on st.stop_id = s.id
                        where t.status in ('DISPATCHED','ACCEPTED','IN_PROGRESS') and t.kind = 'OWN'
                          and t.dispatched_at is not null
                          and s.arrived_at is null and s.status in ('PENDING','EN_ROUTE') and st.status = 'PENDING'
                          and not exists (
                              select 1 from dispatch.work_items w
                              where w.stop_id = s.id and w.type = 'STOP_LATE' and w.opened_at >= t.dispatched_at)
                        order by t.id, s.seq""")
                .query((rs, rowNum) -> new WaitingTask(
                        rs.getObject("company_id", UUID.class),
                        rs.getObject("trip_id", UUID.class),
                        rs.getString("code"),
                        rs.getObject("stop_id", UUID.class),
                        rs.getInt("seq"),
                        rs.getObject("order_id", UUID.class),
                        rs.getObject("order_point_id", UUID.class)))
                .list();
    }

    public record ClosedAlert(UUID companyId, UUID workItemId) {}

    /** Đóng cảnh báo không còn đúng: chuyến đã được nhận, đã chạy, bị thu hồi, bị huỷ, gửi lại, hoặc xe đã đến điểm. */
    public List<ClosedAlert> closeOutdated(String note, Instant now) {
        return jdbc.sql("""
                        update dispatch.work_items w
                        set status = 'CLOSED', closed_at = :now, resolution_note = :note, updated_at = :now,
                            version = w.version + 1
                        from dispatch.trips t
                        where t.id = w.trip_id and w.status <> 'CLOSED'
                          and ((w.type = 'TRIP_NOT_ACCEPTED'
                                and (t.status <> 'DISPATCHED' or t.dispatched_at > w.opened_at))
                               or (w.type = 'TRIP_NOT_STARTED'
                                   and (t.status <> 'ACCEPTED' or t.dispatched_at > w.opened_at))
                               or (w.type = 'STOP_LATE'
                                   and (t.status not in ('DISPATCHED','ACCEPTED','IN_PROGRESS')
                                        or exists (select 1 from dispatch.stops s
                                                   where s.id = w.stop_id
                                                     and (s.arrived_at is not null
                                                          or s.status not in ('PENDING','EN_ROUTE'))))))
                        returning w.company_id, w.id""")
                .param("now", Timestamp.from(now))
                .param("note", note)
                .query((rs, rowNum) ->
                        new ClosedAlert(rs.getObject("company_id", UUID.class), rs.getObject("id", UUID.class)))
                .list();
    }
}
