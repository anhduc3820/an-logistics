package vn.anlogistics.tms.dispatch.infrastructure;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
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
            @Nullable String sourceRefType,
            @Nullable UUID sourceRefId,
            @Nullable UUID driverUserId,
            long version) {}

    /** Chuyến đã gửi mà tài xế chưa mở xem, chưa được báo cho lần gửi này (BR-29). */
    public record UnseenTrip(UUID companyId, UUID tripId, String tripCode, Instant dispatchedAt) {}

    public static final String ORDER_POINT = "OrderPoint";

    /** {@code source_ref_type} của việc sinh từ sự kiện điện thoại không gửi được (Đ-62). */
    public static final String UNDELIVERED_EVENT = "UndeliveredEvent";

    private static final String COLUMNS = """
            id, type, severity, status, title, trip_id, stop_id, order_id, assignee_user_id, opened_at, closed_at,
            resolution_note, source_ref_type, source_ref_id, driver_user_id, version""";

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
    public void announce(UUID companyId, UUID workItemId) {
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

    /** {@code source_ref_id} là mã sự kiện gây ra bất thường. */
    public void openDataAnomaly(
            UUID id, vn.anlogistics.tms.shared.events.execution.DataAnomalyDetected event, String title, Instant now) {
        jdbc.sql("""
                        insert into dispatch.work_items (
                            id, company_id, created_at, updated_at, type, severity, title, trip_id, source_ref_type,
                            source_ref_id, opened_at)
                        values (:id, :companyId, :now, :now, 'DATA_ANOMALY', 'NORMAL', :title, :tripId,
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

    /** Mất tín hiệu thiết bị (Đ-24): {@code source_ref_id} là chuyến. */
    public void openStalePosition(UUID id, UUID companyId, UUID tripId, String title, Instant now) {
        jdbc.sql("""
                        insert into dispatch.work_items (
                            id, company_id, created_at, updated_at, type, severity, title, trip_id, source_ref_type,
                            source_ref_id, opened_at)
                        values (:id, :companyId, :now, :now, 'DATA_ANOMALY', 'NORMAL', :title, :tripId, 'Trip',
                            :tripId, :now)""")
                .param("id", id)
                .param("companyId", companyId)
                .param("tripId", tripId)
                .param("title", title)
                .param("now", Timestamp.from(now))
                .update();
        announce(companyId, id);
    }

    /** {@code source_ref_id} là mã bản ghi sự cố. */
    public void openIncident(
            UUID id,
            UUID companyId,
            String type,
            String severity,
            String title,
            @Nullable UUID tripId,
            UUID incidentId,
            UUID driverUserId,
            Instant now) {
        open(id, companyId, type, severity, title, tripId, "Incident", incidentId, driverUserId, now);
    }

    /** Đ-62: {@code source_ref_id} là mã sự kiện do điện thoại tạo. */
    public void openUndeliveredEvent(
            UUID id,
            UUID companyId,
            String type,
            String severity,
            String title,
            @Nullable UUID tripId,
            UUID undeliveredEventId,
            @Nullable UUID driverUserId,
            Instant now) {
        open(id, companyId, type, severity, title, tripId, UNDELIVERED_EVENT, undeliveredEventId, driverUserId, now);
    }

    /** Việc do hệ thống tự mở; chỉ mục duy nhất giữ một việc đang mở cho mỗi chuyến, điểm hoặc bản ghi lệch (Đ-74). */
    public record NewAlert(
            UUID id,
            UUID companyId,
            String type,
            String severity,
            String title,
            @Nullable UUID tripId,
            @Nullable UUID stopId,
            @Nullable UUID orderId,
            String sourceRefType,
            UUID sourceRefId,
            @Nullable UUID driverUserId) {}

    /** @return {@code false} nếu đã có việc cùng loại đang mở */
    public boolean openOnce(NewAlert alert, Instant now) {
        boolean opened = jdbc.sql("""
                                insert into dispatch.work_items (
                                    id, company_id, created_at, updated_at, type, severity, title, trip_id, stop_id,
                                    order_id, source_ref_type, source_ref_id, driver_user_id, opened_at)
                                values (:id, :companyId, :now, :now, :type, :severity, :title, :tripId, :stopId,
                                    :orderId, :sourceRefType, :sourceRefId, :driverUserId, :now)
                                on conflict do nothing""")
                        .param("id", alert.id())
                        .param("companyId", alert.companyId())
                        .param("type", alert.type())
                        .param("severity", alert.severity())
                        .param("title", alert.title())
                        .param("tripId", alert.tripId())
                        .param("stopId", alert.stopId())
                        .param("orderId", alert.orderId())
                        .param("sourceRefType", alert.sourceRefType())
                        .param("sourceRefId", alert.sourceRefId())
                        .param("driverUserId", alert.driverUserId())
                        .param("now", Timestamp.from(now))
                        .update()
                == 1;
        if (opened) {
            announce(alert.companyId(), alert.id());
        }
        return opened;
    }

    private void open(
            UUID id,
            UUID companyId,
            String type,
            String severity,
            String title,
            @Nullable UUID tripId,
            String sourceRefType,
            UUID sourceRefId,
            @Nullable UUID driverUserId,
            Instant now) {
        jdbc.sql("""
                        insert into dispatch.work_items (
                            id, company_id, created_at, updated_at, type, severity, title, trip_id, source_ref_type,
                            source_ref_id, driver_user_id, opened_at)
                        values (:id, :companyId, :now, :now, :type, :severity, :title, :tripId, :sourceRefType,
                            :sourceRefId, :driverUserId, :now)""")
                .param("id", id)
                .param("companyId", companyId)
                .param("type", type)
                .param("severity", severity)
                .param("title", title)
                .param("tripId", tripId)
                .param("sourceRefType", sourceRefType)
                .param("sourceRefId", sourceRefId)
                .param("driverUserId", driverUserId)
                .param("now", Timestamp.from(now))
                .update();
        announce(companyId, id);
    }

    public record WaitingSos(
            UUID companyId, UUID id, @Nullable UUID tripId, Instant openedAt) {}

    public List<WaitingSos> findWaitingSos() {
        return jdbc.sql("""
                        select company_id, id, trip_id, opened_at
                        from dispatch.work_items
                        where type = 'SOS' and status = 'OPEN' and assignee_user_id is null and escalated_at is null""")
                .query((rs, rowNum) -> new WaitingSos(
                        rs.getObject("company_id", UUID.class),
                        rs.getObject("id", UUID.class),
                        rs.getObject("trip_id", UUID.class),
                        rs.getTimestamp("opened_at").toInstant()))
                .list();
    }

    /** @return {@code false} khi đã có người nhận hoặc đã leo thang */
    public boolean markEscalated(UUID companyId, UUID id, Instant now) {
        return jdbc.sql("""
                        update dispatch.work_items
                        set escalated_at = :now, updated_at = :now
                        where company_id = :companyId and id = :id and status = 'OPEN'
                          and assignee_user_id is null and escalated_at is null""")
                        .param("companyId", companyId)
                        .param("id", id)
                        .param("now", Timestamp.from(now))
                        .update()
                == 1;
    }

    /** Dữ liệu để xử lý hàng còn trên xe (Đ-17). */
    public record ReturnContext(
            UUID id,
            @Nullable UUID tripId,
            @Nullable UUID orderId,
            @Nullable UUID stopTaskId,
            @Nullable String issueType,
            @Nullable String issueItems,
            @Nullable String sourceRefType,
            @Nullable UUID sourceRefId,
            @Nullable UUID returnOrderId) {}

    public Optional<ReturnContext> findReturnContext(UUID companyId, UUID id) {
        return jdbc.sql("""
                        select id, trip_id, order_id, stop_task_id, issue_type, issue_items::text, source_ref_type,
                               source_ref_id, return_order_id
                        from dispatch.work_items
                        where company_id = :companyId and id = :id and type = 'STOP_ISSUE'""")
                .param("companyId", companyId)
                .param("id", id)
                .query((rs, rowNum) -> new ReturnContext(
                        rs.getObject("id", UUID.class),
                        rs.getObject("trip_id", UUID.class),
                        rs.getObject("order_id", UUID.class),
                        rs.getObject("stop_task_id", UUID.class),
                        rs.getString("issue_type"),
                        rs.getString("issue_items"),
                        rs.getString("source_ref_type"),
                        rs.getObject("source_ref_id", UUID.class),
                        rs.getObject("return_order_id", UUID.class)))
                .optional();
    }

    /** Số lượng các ngoại lệ đã ghi trên một đơn, kèm việc xảy ra ngoại lệ. */
    public record IssueLines(UUID stopTaskId, UUID orderPointId, String itemsJson) {}

    public List<IssueLines> issueLinesOfOrder(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select w.stop_task_id, t.order_point_id, w.issue_items::text as issue_items
                        from dispatch.work_items w
                        join dispatch.stop_tasks t on t.id = w.stop_task_id
                        where w.company_id = :companyId and w.order_id = :orderId and w.type = 'STOP_ISSUE'
                          and w.issue_items is not null""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query((rs, rowNum) -> new IssueLines(
                        rs.getObject("stop_task_id", UUID.class),
                        rs.getObject("order_point_id", UUID.class),
                        rs.getString("issue_items")))
                .list();
    }

    /**
     * Phần hàng của một đơn đã có đơn trả.
     *
     * @param wholeOrder đơn trả của lần huỷ muộn, trả mọi hàng còn lại
     * @param deliveryPoints các điểm giao có đơn trả riêng, tạo từ ngoại lệ tại điểm đó
     */
    public record ReturnCoverage(boolean wholeOrder, Set<UUID> deliveryPoints) {

        public static final ReturnCoverage NONE = new ReturnCoverage(false, Set.of());

        public boolean covers(UUID deliveryPointId) {
            return wholeOrder || deliveryPoints.contains(deliveryPointId);
        }
    }

    /** @param exceptItemId việc đang được xử lý: đơn trả của chính nó không tính */
    public ReturnCoverage returnCoverage(UUID companyId, UUID orderId, @Nullable UUID exceptItemId) {
        var points = jdbc.sql("""
                        select t.order_point_id
                        from dispatch.work_items w
                        left join dispatch.stop_tasks t on t.id = w.stop_task_id
                        where w.company_id = :companyId and w.order_id = :orderId and w.return_order_id is not null
                          and w.id is distinct from cast(:exceptItemId as uuid)""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .param("exceptItemId", exceptItemId)
                .query((rs, rowNum) -> Optional.ofNullable(rs.getObject("order_point_id", UUID.class)))
                .list();
        return new ReturnCoverage(
                points.stream().anyMatch(Optional::isEmpty),
                points.stream().flatMap(Optional::stream).collect(Collectors.toSet()));
    }

    /** Các đơn trả tạo từ việc cần xử lý của đơn, kể cả việc đã đóng. */
    public Set<UUID> returnOrderIds(UUID companyId, UUID orderId) {
        return Set.copyOf(jdbc.sql("""
                        select distinct return_order_id from dispatch.work_items
                        where company_id = :companyId and order_id = :orderId and return_order_id is not null""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(UUID.class)
                .list());
    }

    public void setReturnOrder(UUID companyId, UUID id, @Nullable UUID returnOrderId, Instant now) {
        jdbc.sql("""
                        update dispatch.work_items
                        set return_order_id = :returnOrderId, updated_at = :now
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", id)
                .param("returnOrderId", returnOrderId)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** Việc {@code STOP_ISSUE} gắn với cả đơn: huỷ muộn khi hàng đã lên xe (BR-04), đơn dở dang khi chuyến dừng (Đ-60). */
    public void openForOrder(UUID id, UUID companyId, UUID tripId, UUID orderId, String title, Instant now) {
        insertForOrder(id, companyId, tripId, orderId, "Order", orderId, title, now);
    }

    /** Như {@link #openForOrder}, nói về một điểm của đơn (Đ-63). */
    public void openForPoint(
            UUID id, UUID companyId, UUID tripId, UUID orderId, UUID orderPointId, String title, Instant now) {
        insertForOrder(id, companyId, tripId, orderId, ORDER_POINT, orderPointId, title, now);
    }

    /** Đã từng mở việc cho điểm này, kể cả việc đã đóng. */
    public boolean existsForPoint(UUID companyId, UUID orderId, UUID orderPointId) {
        return jdbc.sql("""
                        select exists (
                            select 1 from dispatch.work_items
                            where company_id = :companyId and order_id = :orderId
                              and source_ref_type = :refType and source_ref_id = :refId)""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .param("refType", ORDER_POINT)
                .param("refId", orderPointId)
                .query(Boolean.class)
                .single();
    }

    private void insertForOrder(
            UUID id,
            UUID companyId,
            UUID tripId,
            UUID orderId,
            String sourceRefType,
            UUID sourceRefId,
            String title,
            Instant now) {
        jdbc.sql("""
                        insert into dispatch.work_items (
                            id, company_id, created_at, updated_at, type, severity, title, trip_id, order_id,
                            source_ref_type, source_ref_id, opened_at)
                        values (:id, :companyId, :now, :now, 'STOP_ISSUE', 'NORMAL', :title, :tripId, :orderId,
                            :sourceRefType, :sourceRefId, :now)""")
                .param("sourceRefType", sourceRefType)
                .param("sourceRefId", sourceRefId)
                .param("id", id)
                .param("companyId", companyId)
                .param("tripId", tripId)
                .param("orderId", orderId)
                .param("title", title)
                .param("now", Timestamp.from(now))
                .update();
        announce(companyId, id);
    }

    /** BR-22: việc cần xử lý {@code EDIT_APPROVAL} cho lần sửa số liệu vượt ngưỡng. */
    public void openEditApproval(
            UUID id, UUID companyId, UUID tripId, @Nullable UUID stopId, UUID correctionId, String title, Instant now) {
        jdbc.sql("""
                        insert into dispatch.work_items (
                            id, company_id, created_at, updated_at, type, severity, title, trip_id, stop_id,
                            source_ref_type, source_ref_id, opened_at)
                        values (:id, :companyId, :now, :now, 'EDIT_APPROVAL', 'NORMAL', :title, :tripId, :stopId,
                            'Correction', :correctionId, :now)""")
                .param("id", id)
                .param("companyId", companyId)
                .param("tripId", tripId)
                .param("stopId", stopId)
                .param("title", title)
                .param("correctionId", correctionId)
                .param("now", Timestamp.from(now))
                .update();
        announce(companyId, id);
    }

    /**
     * Đóng việc cần xử lý gắn với đối tượng nguồn khi đối tượng đó đã được xử lý xong (BR-22, Đ-62).
     *
     * @param actorId người của văn phòng đã xử lý; {@code null} thì không gán người nhận
     */
    public void closeBySourceRef(
            UUID companyId, String sourceRefType, UUID sourceRefId, String note, Instant now, @Nullable UUID actorId) {
        List<UUID> ids = jdbc.sql("""
                        update dispatch.work_items
                        set status = 'CLOSED', closed_at = :now, resolution_note = :note,
                            assignee_user_id = coalesce(assignee_user_id, :actorId),
                            updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and source_ref_type = :refType and source_ref_id = :refId
                          and status <> 'CLOSED'
                        returning id""")
                .param("now", Timestamp.from(now))
                .param("note", note)
                .param("actorId", actorId)
                .param("companyId", companyId)
                .param("refType", sourceRefType)
                .param("refId", sourceRefId)
                .query(UUID.class)
                .list();
        ids.forEach(workItemId -> announce(companyId, workItemId));
    }

    /** BR-13, BR-06: việc {@code STOP_ISSUE}; {@code source_ref_id} là mã sự kiện tài xế (Đ-41). */
    public void openStopIssue(UUID id, StopIssueReported event, String itemsJson, String title, Instant now) {
        jdbc.sql("""
                        insert into dispatch.work_items (
                            id, company_id, created_at, updated_at, type, severity, title, trip_id, stop_id, order_id,
                            source_ref_type, source_ref_id, opened_at, stop_task_id, issue_type, issue_items)
                        values (:id, :companyId, :now, :now, 'STOP_ISSUE', 'NORMAL', :title, :tripId, :stopId,
                            :orderId, 'DriverEvent', :eventId, :now, :stopTaskId, :issueType,
                            cast(:items as jsonb))""")
                .param("id", id)
                .param("companyId", event.companyId())
                .param("tripId", event.tripId())
                .param("stopId", event.stopId())
                .param("orderId", event.orderId())
                .param("title", title)
                .param("eventId", event.sourceEventId())
                .param("stopTaskId", event.stopTaskId())
                .param("issueType", event.issueType())
                .param("items", itemsJson)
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
                rs.getString("source_ref_type"),
                rs.getObject("source_ref_id", UUID.class),
                rs.getObject("driver_user_id", UUID.class),
                rs.getLong("version"));
    }
}
