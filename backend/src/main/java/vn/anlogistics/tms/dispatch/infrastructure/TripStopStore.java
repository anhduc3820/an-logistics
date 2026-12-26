package vn.anlogistics.tms.dispatch.infrastructure;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.dispatch.domain.HandledBy;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopMilestonePolicy;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;

/** Điểm dừng và việc tại điểm dừng của chuyến ({@code dispatch.stops}, {@code dispatch.stop_tasks}). Không xoá dòng. */
@Repository
public class TripStopStore {

    private final JdbcClient jdbc;

    TripStopStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insertStop(UUID companyId, TripStore.StopRow stop, Instant now, @Nullable UUID actorId) {
        jdbc.sql("""
                        insert into dispatch.stops (
                            id, company_id, created_at, created_by, updated_at, updated_by, trip_id, seq,
                            location_id, address_text, geo, geofence_radius_m, status)
                        values (:id, :companyId, :now, :actorId, :now, :actorId, :tripId, :seq, :locationId,
                            :addressText,
                            case when cast(:lng as double precision) is null
                                   or cast(:lat as double precision) is null then null
                                 else ST_SetSRID(ST_MakePoint(cast(:lng as double precision),
                                                              cast(:lat as double precision)), 4326)::geography end,
                            :radius, :status)""")
                .param("id", stop.id())
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .param("tripId", stop.tripId())
                .param("seq", stop.seq())
                .param("locationId", stop.locationId())
                .param("addressText", stop.addressText())
                .param("lat", stop.lat())
                .param("lng", stop.lng())
                .param("radius", stop.geofenceRadiusM())
                .param("status", stop.status().name())
                .update();
    }

    public void insertTask(UUID companyId, TripStore.TaskRow task, Instant now, @Nullable UUID actorId) {
        jdbc.sql("""
                        insert into dispatch.stop_tasks (
                            id, company_id, created_at, created_by, updated_at, updated_by, stop_id, order_id,
                            order_point_id, status)
                        values (:id, :companyId, :now, :actorId, :now, :actorId, :stopId, :orderId, :pointId,
                            :status)""")
                .param("id", task.id())
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .param("stopId", task.stopId())
                .param("orderId", task.orderId())
                .param("pointId", task.orderPointId())
                .param("status", task.status().name())
                .update();
    }

    /** Việc lấy của đơn trả gắn vào chuyến: hàng đã ở trên xe nên {@code DONE} ngay (Đ-17). */
    public void insertDonePickup(
            UUID companyId, TripStore.TaskRow task, @Nullable UUID originEventId, Instant now, @Nullable UUID actorId) {
        jdbc.sql("""
                        insert into dispatch.stop_tasks (
                            id, company_id, created_at, created_by, updated_at, updated_by, stop_id, order_id,
                            order_point_id, status, completed_at, origin_event_id)
                        values (:id, :companyId, :now, :actorId, :now, :actorId, :stopId, :orderId, :pointId,
                            'DONE', :now, :originEventId)""")
                .param("id", task.id())
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .param("stopId", task.stopId())
                .param("orderId", task.orderId())
                .param("pointId", task.orderPointId())
                .param("originEventId", originEventId)
                .update();
    }

    public List<TripStore.StopRow> findStops(UUID companyId, UUID tripId) {
        return jdbc.sql("""
                        select id, trip_id, seq, actual_seq, location_id, address_text, ST_Y(geo::geometry) as lat,
                               ST_X(geo::geometry) as lng, geofence_radius_m, status, arrived_at, work_started_at,
                               done_at, departed_at, handled_by, geofence_mismatch, skip_reason_code
                        from dispatch.stops
                        where company_id = :companyId and trip_id = :tripId
                        order by seq""")
                .param("companyId", companyId)
                .param("tripId", tripId)
                .query(TripStopStore::mapStop)
                .list();
    }

    public Optional<TripStore.StopRow> findStop(UUID companyId, UUID tripId, UUID stopId) {
        return jdbc.sql("""
                        select id, trip_id, seq, actual_seq, location_id, address_text, ST_Y(geo::geometry) as lat,
                               ST_X(geo::geometry) as lng, geofence_radius_m, status, arrived_at, work_started_at,
                               done_at, departed_at, handled_by, geofence_mismatch, skip_reason_code
                        from dispatch.stops
                        where company_id = :companyId and trip_id = :tripId and id = :stopId""")
                .param("companyId", companyId)
                .param("tripId", tripId)
                .param("stopId", stopId)
                .query(TripStopStore::mapStop)
                .optional();
    }

    public List<TripStore.TaskRow> findTasks(UUID companyId, UUID tripId) {
        return jdbc.sql("""
                        select t.id, t.stop_id, t.order_id, t.order_point_id, t.status, t.completed_at,
                               t.recipient_name, t.required_photos,
                               t.signature_required, t.document_photo_required, t.recipient_name_required,
                               t.paperwork_collect_required, t.pallet_return_required
                        from dispatch.stop_tasks t join dispatch.stops s on s.id = t.stop_id
                        where t.company_id = :companyId and s.trip_id = :tripId
                        order by s.seq, t.created_at, t.id""")
                .param("companyId", companyId)
                .param("tripId", tripId)
                .query((rs, rowNum) -> new TripStore.TaskRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("stop_id", UUID.class),
                        rs.getObject("order_id", UUID.class),
                        rs.getObject("order_point_id", UUID.class),
                        StopTaskStatus.valueOf(rs.getString("status")),
                        TripStore.instant(rs, "completed_at"),
                        rs.getString("recipient_name"),
                        new ProofRequirements(
                                rs.getInt("required_photos"),
                                rs.getBoolean("signature_required"),
                                rs.getBoolean("document_photo_required"),
                                rs.getBoolean("recipient_name_required"),
                                rs.getBoolean("paperwork_collect_required"),
                                rs.getBoolean("pallet_return_required"))))
                .list();
    }

    public void updateStopSeq(UUID companyId, UUID stopId, int seq, Instant now) {
        jdbc.sql("""
                        update dispatch.stops
                        set seq = :seq, updated_at = :now, version = version + 1
                        where company_id = :companyId and id = :id and seq <> :seq""")
                .param("companyId", companyId)
                .param("id", stopId)
                .param("seq", seq)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** Điểm đơn đang có việc hiệu lực (cùng điều kiện với chỉ mục {@code uq_stop_tasks_active}). */
    public Set<UUID> pointsWithActiveTask(UUID companyId, Collection<UUID> orderPointIds) {
        if (orderPointIds.isEmpty()) {
            return Set.of();
        }
        return jdbc.sql("""
                        select order_point_id from dispatch.stop_tasks
                        where company_id = :companyId and order_point_id in (:ids)
                          and status not in ('CANCELLED','TRANSFERRED')""").param("companyId", companyId).param("ids", orderPointIds).query(UUID.class).list().stream()
                .collect(Collectors.toSet());
    }

    public void updateProof(UUID companyId, UUID taskId, ProofRequirements proof, Instant now, @Nullable UUID actorId) {
        jdbc.sql("""
                        update dispatch.stop_tasks
                        set required_photos = :photos, signature_required = :signature,
                            document_photo_required = :documentPhoto, recipient_name_required = :recipientName,
                            paperwork_collect_required = :paperwork, pallet_return_required = :palletReturn,
                            updated_at = :now, updated_by = :actorId,
                            version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", taskId)
                .param("photos", proof.requiredPhotos())
                .param("signature", proof.signatureRequired())
                .param("documentPhoto", proof.documentPhotoRequired())
                .param("recipientName", proof.recipientNameRequired())
                .param("paperwork", proof.paperworkCollectRequired())
                .param("palletReturn", proof.palletReturnRequired())
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    /** Đ-51: hạn lưu ảnh riêng của khách, chép vào việc cùng lúc với yêu cầu bằng chứng. */
    public void updatePhotoRetention(UUID companyId, UUID taskId, @Nullable Short photoRetentionMonths) {
        jdbc.sql("""
                        update dispatch.stop_tasks set photo_retention_months = :months
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", taskId)
                .param("months", photoRetentionMonths)
                .update();
    }

    /** Đ-51: hạn lưu ảnh riêng của các việc; việc không có hạn riêng không xuất hiện. */
    public Map<UUID, Short> photoRetentionOverrides(UUID companyId, Collection<UUID> taskIds) {
        if (taskIds.isEmpty()) {
            return Map.of();
        }
        var result = new HashMap<UUID, Short>();
        jdbc.sql("""
                        select id, photo_retention_months from dispatch.stop_tasks
                        where company_id = :companyId and id in (:ids) and photo_retention_months is not null""")
                .param("companyId", companyId)
                .param("ids", taskIds)
                .query((rs, n) -> {
                    result.put(rs.getObject("id", UUID.class), rs.getShort("photo_retention_months"));
                    return null;
                })
                .list();
        return result;
    }

    /** Đ-51: việc có hạn riêng ngắn hơn hạn chung và đã quá hạn riêng (tính từ lúc hoàn thành). */
    public Map<UUID, Short> tasksPastShortRetention(UUID companyId, int defaultMonths, Instant now, int limit) {
        var result = new HashMap<UUID, Short>();
        jdbc.sql("""
                        select id, photo_retention_months from dispatch.stop_tasks
                        where company_id = :companyId
                          and photo_retention_months is not null and photo_retention_months < :defaultMonths
                          and completed_at is not null
                          and completed_at < (:now at time zone 'Asia/Ho_Chi_Minh'
                                              - make_interval(months => photo_retention_months::int))
                                             at time zone 'Asia/Ho_Chi_Minh'
                        order by completed_at limit :limit""")
                .param("companyId", companyId)
                .param("defaultMonths", defaultMonths)
                .param("now", Timestamp.from(now))
                .param("limit", limit)
                .query((rs, n) -> {
                    result.put(rs.getObject("id", UUID.class), rs.getShort("photo_retention_months"));
                    return null;
                })
                .list();
        return result;
    }

    /** Chuyến chưa kết thúc đang chứa việc hiệu lực của đơn, theo thứ tự ID để khoá không chéo nhau. */
    public List<UUID> openTripsOfOrder(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select distinct tr.id
                        from dispatch.stop_tasks t
                        join dispatch.stops s on s.id = t.stop_id
                        join dispatch.trips tr on tr.id = s.trip_id
                        where t.company_id = :companyId and t.order_id = :orderId
                          and t.status not in ('CANCELLED','TRANSFERRED')
                          and tr.status not in ('COMPLETED','CANCELLED')
                        order by tr.id""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(UUID.class)
                .list();
    }

    /** BR-26: việc chưa làm sang chuyến mới; chỉ mục việc hiệu lực không còn tính việc này. */
    public void transferTask(UUID companyId, UUID taskId, Instant now) {
        jdbc.sql("""
                        update dispatch.stop_tasks
                        set status = 'TRANSFERRED', updated_at = :now, updated_by = null, version = version + 1
                        where company_id = :companyId and id = :id and status = 'PENDING'""")
                .param("companyId", companyId)
                .param("id", taskId)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * Một việc của đơn, kèm chuyến chứa nó.
     *
     * @param changedAt lần đổi cuối theo giờ máy chủ: việc đã huỷ thì là lúc bị huỷ hoặc bị bỏ khỏi chuyến
     */
    public record OrderTask(
            UUID tripId,
            TripStatus tripStatus,
            TripStore.TaskRow task,
            @Nullable Instant changedAt) {

        public OrderTask(UUID tripId, TripStatus tripStatus, TripStore.TaskRow task) {
            this(tripId, tripStatus, task, null);
        }
    }

    /** Mọi việc của một đơn trên mọi chuyến, kể cả chuyến đã kết thúc, theo thứ tự tạo chuyến. */
    public List<OrderTask> findOrderTasks(UUID companyId, UUID orderId) {
        var trips = jdbc.sql("""
                        select distinct tr.id, tr.status, tr.created_at
                        from dispatch.stop_tasks t
                        join dispatch.stops s on s.id = t.stop_id
                        join dispatch.trips tr on tr.id = s.trip_id
                        where t.company_id = :companyId and t.order_id = :orderId
                        order by tr.created_at, tr.id""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query((rs, rowNum) ->
                        Map.entry(rs.getObject("id", UUID.class), TripStatus.valueOf(rs.getString("status"))))
                .list();
        var changedAt = new HashMap<UUID, Instant>();
        jdbc.sql("""
                        select id, updated_at from dispatch.stop_tasks
                        where company_id = :companyId and order_id = :orderId""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query((rs, rowNum) -> Map.entry(
                        rs.getObject("id", UUID.class),
                        rs.getTimestamp("updated_at").toInstant()))
                .list()
                .forEach(e -> changedAt.put(e.getKey(), e.getValue()));
        return trips.stream()
                .flatMap(trip -> findTasks(companyId, trip.getKey()).stream()
                        .filter(t -> t.orderId().equals(orderId))
                        .map(t -> new OrderTask(trip.getKey(), trip.getValue(), t, changedAt.get(t.id()))))
                .toList();
    }

    public void cancelTask(UUID companyId, UUID taskId, Instant now) {
        jdbc.sql("""
                        update dispatch.stop_tasks
                        set status = 'CANCELLED', updated_at = :now, updated_by = null, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", taskId)
                .param("now", Timestamp.from(now))
                .update();
    }

    public void completeTask(
            UUID companyId,
            UUID taskId,
            StopTaskStatus status,
            @Nullable String recipientName,
            @Nullable Integer palletsDelivered,
            @Nullable Integer palletsReturned,
            boolean backfilled,
            Instant completedAt,
            Instant now,
            @Nullable UUID actorId) {
        jdbc.sql("""
                        update dispatch.stop_tasks
                        set status = :status,
                            completed_at = :completedAt,
                            recipient_name = :recipientName,
                            pallets_delivered = :palletsDelivered,
                            pallets_returned = :palletsReturned,
                            backfilled = :backfilled,
                            updated_at = :now,
                            updated_by = :actorId,
                            version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", taskId)
                .param("status", status.name())
                .param("completedAt", Timestamp.from(completedAt))
                .param("recipientName", recipientName)
                .param("palletsDelivered", palletsDelivered)
                .param("palletsReturned", palletsReturned)
                .param("backfilled", backfilled)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    /** BR-18: điểm có mốc do điều phối nhập bù. */
    public void markStopBackfilled(UUID companyId, UUID stopId) {
        jdbc.sql("update dispatch.stops set backfilled = true where company_id = :companyId and id = :id")
                .param("companyId", companyId)
                .param("id", stopId)
                .update();
    }

    public void updateStopStatus(UUID companyId, UUID stopId, StopStatus status, Instant now) {
        jdbc.sql("""
                        update dispatch.stops
                        set status = :status, updated_at = :now, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", stopId)
                .param("status", status.name())
                .param("now", Timestamp.from(now))
                .update();
    }

    public void updateStopSnapshot(
            UUID companyId, UUID stopId, StopMilestonePolicy.StopSnapshot snap, Instant now, @Nullable UUID actorId) {
        jdbc.sql("""
                        update dispatch.stops
                        set status = :status,
                            arrived_at = :arrivedAt,
                            work_started_at = :workStartedAt,
                            done_at = :doneAt,
                            departed_at = :departedAt,
                            handled_by = :handledBy,
                            geofence_mismatch = :geofenceMismatch,
                            skip_reason_code = :skipReasonCode,
                            updated_at = :now,
                            updated_by = :actorId,
                            version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", stopId)
                .param("status", snap.status().name())
                .param("arrivedAt", TripStore.timestamp(snap.arrivedAt()))
                .param("workStartedAt", TripStore.timestamp(snap.workStartedAt()))
                .param("doneAt", TripStore.timestamp(snap.doneAt()))
                .param("departedAt", TripStore.timestamp(snap.departedAt()))
                .param("handledBy", snap.handledBy() != null ? snap.handledBy().name() : null)
                .param("geofenceMismatch", snap.geofenceMismatch())
                .param("skipReasonCode", snap.skipReasonCode())
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    public void updateStopActualSeq(UUID companyId, UUID stopId, int actualSeq, Instant now, @Nullable UUID actorId) {
        jdbc.sql("""
                        update dispatch.stops
                        set actual_seq = :actualSeq, updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", stopId)
                .param("actualSeq", actualSeq)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    private static TripStore.StopRow mapStop(ResultSet rs, int rowNum) throws SQLException {
        return new TripStore.StopRow(
                rs.getObject("id", UUID.class),
                rs.getObject("trip_id", UUID.class),
                rs.getInt("seq"),
                rs.getObject("actual_seq", Integer.class),
                rs.getObject("location_id", UUID.class),
                rs.getString("address_text"),
                rs.getObject("lat", Double.class),
                rs.getObject("lng", Double.class),
                rs.getObject("geofence_radius_m", Integer.class),
                StopStatus.valueOf(rs.getString("status")),
                TripStore.instant(rs, "arrived_at"),
                TripStore.instant(rs, "work_started_at"),
                TripStore.instant(rs, "done_at"),
                TripStore.instant(rs, "departed_at"),
                HandledBy.parse(rs.getString("handled_by")),
                rs.getBoolean("geofence_mismatch"),
                rs.getString("skip_reason_code"));
    }
}
