package vn.anlogistics.tms.dispatch.infrastructure;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.dispatch.domain.WorkItemStatus;
import vn.anlogistics.tms.shared.SseMessage;
import vn.anlogistics.tms.shared.SsePublisher;
import vn.anlogistics.tms.shared.events.execution.StopIssueReported;
import vn.anlogistics.tms.shared.events.execution.SyncConflictDetected;

/** Đọc ghi {@code dispatch.work_items}. Không xoá dòng. */
@Repository
public class WorkItemStore {

    public record Row(
            UUID id,
            String type,
            String severity,
            WorkItemStatus status,
            String title,
            @Nullable UUID tripId,
            @Nullable UUID stopId,
            @Nullable UUID orderId,
            @Nullable UUID assigneeUserId,
            Instant openedAt,
            @Nullable Instant closedAt,
            @Nullable String resolutionNote,
            long version) {}

    /** Chuyến đã gửi mà tài xế chưa mở xem, chưa được báo cho lần gửi này (BR-29). */
    public record UnseenTrip(UUID companyId, UUID tripId, String tripCode, Instant dispatchedAt) {}

    private static final String COLUMNS = """
            id, type, severity, status, title, trip_id, stop_id, order_id, assignee_user_id, opened_at, closed_at,
            resolution_note, version""";

    /** Không truyền trạng thái thì chỉ lấy việc chưa đóng. */
    private static final String FILTER = """
             from dispatch.work_items
            where company_id = :companyId
              and (status = :status or (cast(:status as text) is null and status <> 'CLOSED'))""";

    private final JdbcClient jdbc;
    private final SsePublisher sse;

    public WorkItemStore(JdbcClient jdbc, SsePublisher sse) {
        this.jdbc = jdbc;
        this.sse = sse;
    }

    /** Báo màn hình điều phối tải lại việc cần xử lý (tab 4): sau commit, chỉ mang mã. */
    private void announce(UUID companyId, UUID workItemId) {
        sse.publishAfterCommit(
                new SseMessage(companyId, SseMessage.Type.WORK_ITEM, Map.of("workItemId", workItemId.toString())));
    }

    public List<Row> list(UUID companyId, @Nullable WorkItemStatus status, int page, int size) {
        return jdbc.sql("select " + COLUMNS + FILTER + """
                         order by array_position(array['CRITICAL','HIGH','NORMAL','LOW'], severity), opened_at, id
                        limit :limit offset :offset""")
                .param("companyId", companyId)
                .param("status", status == null ? null : status.name())
                .param("limit", size)
                .param("offset", (long) page * size)
                .query(WorkItemStore::map)
                .list();
    }

    public long count(UUID companyId, @Nullable WorkItemStatus status) {
        return jdbc.sql("select count(*)" + FILTER)
                .param("companyId", companyId)
                .param("status", status == null ? null : status.name())
                .query(Long.class)
                .single();
    }

    public Optional<Row> findById(UUID companyId, UUID id) {
        return jdbc.sql("select " + COLUMNS + " from dispatch.work_items where company_id = :companyId and id = :id")
                .param("companyId", companyId)
                .param("id", id)
                .query(WorkItemStore::map)
                .optional();
    }

    /** @return {@code false} nếu phiên bản đã đổi */
    public boolean assign(UUID companyId, UUID id, long version, UUID assignee, Instant now, UUID actorId) {
        boolean updated = jdbc.sql("""
                                update dispatch.work_items
                                set status = 'IN_PROGRESS', assignee_user_id = :assignee, updated_at = :now,
                                    updated_by = :actorId, version = version + 1
                                where company_id = :companyId and id = :id and version = :version""")
                        .param("companyId", companyId)
                        .param("id", id)
                        .param("version", version)
                        .param("assignee", assignee)
                        .param("now", Timestamp.from(now))
                        .param("actorId", actorId)
                        .update()
                == 1;
        if (updated) {
            announce(companyId, id);
        }
        return updated;
    }

    /** @return {@code false} nếu phiên bản đã đổi */
    public boolean close(UUID companyId, UUID id, long version, String note, Instant now, UUID actorId) {
        boolean updated = jdbc.sql("""
                                update dispatch.work_items
                                set status = 'CLOSED', closed_at = :now, resolution_note = :note,
                                    assignee_user_id = coalesce(assignee_user_id, :actorId), updated_at = :now,
                                    updated_by = :actorId, version = version + 1
                                where company_id = :companyId and id = :id and version = :version""")
                        .param("companyId", companyId)
                        .param("id", id)
                        .param("version", version)
                        .param("note", note)
                        .param("now", Timestamp.from(now))
                        .param("actorId", actorId)
                        .update()
                == 1;
        if (updated) {
            announce(companyId, id);
        }
        return updated;
    }

    /** Mọi công ty; ngưỡng phút do nơi gọi lọc theo cài đặt từng công ty. */
    public List<UnseenTrip> findUnseenTrips() {
        return jdbc.sql("""
                        select t.company_id, t.id, t.code, t.dispatched_at
                        from dispatch.trips t
                        where t.status = 'DISPATCHED' and t.first_seen_at is null and t.dispatched_at is not null
                          and not exists (
                              select 1 from dispatch.work_items w
                              where w.trip_id = t.id and w.type = 'TRIP_UNSEEN' and w.opened_at >= t.dispatched_at)""")
                .query((rs, rowNum) -> new UnseenTrip(
                        rs.getObject("company_id", UUID.class),
                        rs.getObject("id", UUID.class),
                        rs.getString("code"),
                        rs.getTimestamp("dispatched_at").toInstant()))
                .list();
    }

    public void openTripUnseen(UUID id, UnseenTrip trip, String title, Instant now) {
        jdbc.sql("""
                        insert into dispatch.work_items (
                            id, company_id, created_at, updated_at, type, severity, title, trip_id, source_ref_type,
                            source_ref_id, opened_at)
                        values (:id, :companyId, :now, :now, 'TRIP_UNSEEN', 'HIGH', :title, :tripId, 'Trip', :tripId,
                            :now)""")
                .param("id", id)
                .param("companyId", trip.companyId())
                .param("tripId", trip.tripId())
                .param("title", title)
                .param("now", Timestamp.from(now))
                .update();
        announce(trip.companyId(), id);
    }

    /** BR-16: việc {@code SYNC_CONFLICT}; {@code source_ref_id} là mã sự kiện tài xế gây xung đột. */
    public void openSyncConflict(UUID id, SyncConflictDetected event, String title, Instant now) {
        jdbc.sql("""
                        insert into dispatch.work_items (
                            id, company_id, created_at, updated_at, type, severity, title, trip_id, source_ref_type,
                            source_ref_id, opened_at)
                        values (:id, :companyId, :now, :now, 'SYNC_CONFLICT', 'NORMAL', :title, :tripId,
                            'DriverEvent', :eventId, :now)""")
                .param("id", id)
                .param("companyId", event.companyId())
                .param("tripId", event.tripId())
                .param("title", title)
                .param("eventId", event.sourceEventId())
                .param("now", Timestamp.from(now))
                .update();
        announce(event.companyId(), id);
    }

    /** BR-13, BR-06: việc {@code STOP_ISSUE}; {@code source_ref_id} là mã sự kiện tài xế (Đ-41). */
    public void openStopIssue(UUID id, StopIssueReported event, String title, Instant now) {
        jdbc.sql("""
                        insert into dispatch.work_items (
                            id, company_id, created_at, updated_at, type, severity, title, trip_id, stop_id, order_id,
                            source_ref_type, source_ref_id, opened_at)
                        values (:id, :companyId, :now, :now, 'STOP_ISSUE', 'NORMAL', :title, :tripId, :stopId,
                            :orderId, 'DriverEvent', :eventId, :now)""")
                .param("id", id)
                .param("companyId", event.companyId())
                .param("tripId", event.tripId())
                .param("stopId", event.stopId())
                .param("orderId", event.orderId())
                .param("title", title)
                .param("eventId", event.sourceEventId())
                .param("now", Timestamp.from(now))
                .update();
        announce(event.companyId(), id);
    }

    private static Row map(ResultSet rs, int rowNum) throws SQLException {
        var closedAt = rs.getTimestamp("closed_at");
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getString("type"),
                rs.getString("severity"),
                WorkItemStatus.valueOf(rs.getString("status")),
                rs.getString("title"),
                rs.getObject("trip_id", UUID.class),
                rs.getObject("stop_id", UUID.class),
                rs.getObject("order_id", UUID.class),
                rs.getObject("assignee_user_id", UUID.class),
                rs.getTimestamp("opened_at").toInstant(),
                closedAt == null ? null : closedAt.toInstant(),
                rs.getString("resolution_note"),
                rs.getLong("version"));
    }
}
