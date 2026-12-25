package vn.anlogistics.tms.dispatch.infrastructure;

import java.math.BigDecimal;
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
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.domain.HandledBy;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopMilestonePolicy;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.shared.LockTimeout;
import vn.anlogistics.tms.shared.SseMessage;
import vn.anlogistics.tms.shared.SsePublisher;

/** Đọc ghi chuyến, điểm dừng, việc và lịch sử gán trong schema {@code dispatch}. Không xoá dòng. */
@Repository
public class TripStore {

    public record TripRow(
            UUID id,
            UUID companyId,
            @Nullable UUID branchId,
            String code,
            TripKind kind,
            TripStatus status,
            @Nullable UUID vehicleId,
            @Nullable UUID trailerId,
            @Nullable UUID driverId,
            @Nullable UUID driverUserId,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt,
            @Nullable Instant firstSeenAt,
            @Nullable Instant startedAt,
            @Nullable Instant completedAt,
            @Nullable BigDecimal odometerStartKm,
            int waybillVersion,
            Instant updatedAt,
            long version) {

        public TripRow(
                UUID id,
                UUID companyId,
                @Nullable UUID branchId,
                String code,
                TripKind kind,
                TripStatus status,
                @Nullable UUID vehicleId,
                @Nullable UUID trailerId,
                @Nullable UUID driverId,
                @Nullable UUID driverUserId,
                @Nullable Instant plannedStartAt,
                @Nullable Instant plannedEndAt,
                @Nullable Instant firstSeenAt,
                @Nullable Instant completedAt,
                int waybillVersion,
                Instant updatedAt,
                long version) {
            this(
                    id,
                    companyId,
                    branchId,
                    code,
                    kind,
                    status,
                    vehicleId,
                    trailerId,
                    driverId,
                    driverUserId,
                    plannedStartAt,
                    plannedEndAt,
                    firstSeenAt,
                    null,
                    completedAt,
                    null,
                    waybillVersion,
                    updatedAt,
                    version);
        }
    }

    public record StopRow(
            UUID id,
            UUID tripId,
            int seq,
            @Nullable Integer actualSeq,
            @Nullable UUID locationId,
            @Nullable String addressText,
            @Nullable Double lat,
            @Nullable Double lng,
            @Nullable Integer geofenceRadiusM,
            StopStatus status,
            @Nullable Instant arrivedAt,
            @Nullable Instant workStartedAt,
            @Nullable Instant doneAt,
            @Nullable Instant departedAt,
            @Nullable HandledBy handledBy,
            boolean geofenceMismatch,
            @Nullable String skipReasonCode) {

        public StopRow(
                UUID id,
                UUID tripId,
                int seq,
                @Nullable UUID locationId,
                @Nullable String addressText,
                @Nullable Double lat,
                @Nullable Double lng,
                @Nullable Integer geofenceRadiusM,
                StopStatus status) {
            this(
                    id,
                    tripId,
                    seq,
                    null,
                    locationId,
                    addressText,
                    lat,
                    lng,
                    geofenceRadiusM,
                    status,
                    null,
                    null,
                    null,
                    null,
                    null,
                    false,
                    null);
        }

        public StopMilestonePolicy.StopSnapshot toSnapshot() {
            return new StopMilestonePolicy.StopSnapshot(
                    status, arrivedAt, workStartedAt, doneAt, departedAt, handledBy, geofenceMismatch, skipReasonCode);
        }
    }

    public record TaskRow(
            UUID id,
            UUID stopId,
            UUID orderId,
            UUID orderPointId,
            StopTaskStatus status,
            @Nullable Instant completedAt,
            @Nullable String recipientName,
            ProofRequirements proof) {

        public TaskRow(
                UUID id, UUID stopId, UUID orderId, UUID orderPointId, StopTaskStatus status, ProofRequirements proof) {
            this(id, stopId, orderId, orderPointId, status, null, null, proof);
        }
    }

    /** @param referenceAt giờ dùng để xếp chuyến vào ngày: giờ dự kiến, thiếu thì giờ chạy, thiếu nữa thì giờ lập */
    public record ListedTrip(TripRow trip, Instant referenceAt) {}

    /** @param code một phần mã chuyến; @param from đầu khoảng thời gian, trống thì không lọc ngày (cùng {@code to}) */
    public record TripFilter(
            @Nullable String code,
            @Nullable Instant from,
            @Nullable Instant to,
            @Nullable TripStatus status) {}

    /** Chuyến thuê ngoài thường không có giờ dự kiến, nên phải lùi về giờ chạy rồi giờ lập (ENG-411). */
    private static final String LIST_FILTER = """
             from dispatch.trips
            where company_id = :companyId
              and (cast(:status as text) is null or status = :status)
              and (cast(:code as text) is null or code ilike :code)
              and (cast(:from as timestamptz) is null
                   or (coalesce(planned_start_at, started_at, created_at) < :to
                       and coalesce(planned_end_at, planned_start_at, started_at, created_at) >= :from))""";

    private static final String TRIP_COLUMNS = """
            id, company_id, branch_id, code, kind, status, vehicle_id, trailer_id, driver_id, driver_user_id,
            planned_start_at, planned_end_at, first_seen_at, started_at, completed_at, odometer_start_km,
            waybill_version, updated_at, version""";

    private final JdbcClient jdbc;
    private final SsePublisher sse;

    public TripStore(JdbcClient jdbc, SsePublisher sse) {
        this.jdbc = jdbc;
        this.sse = sse;
    }

    /** Báo màn hình điều phối tải lại chuyến (tab 4 § Cập nhật trực tiếp): sau commit, chỉ mang mã và trạng thái. */
    private void announce(UUID companyId, UUID tripId) {
        var status = jdbc.sql("select status from dispatch.trips where company_id = :companyId and id = :id")
                .param("companyId", companyId)
                .param("id", tripId)
                .query(String.class)
                .optional()
                .orElse("UNKNOWN");
        sse.publishAfterCommit(
                new SseMessage(companyId, SseMessage.Type.TRIP, Map.of("tripId", tripId.toString(), "status", status)));
    }

    public void insertTrip(TripRow trip, UUID actorId) {
        jdbc.sql("""
                        insert into dispatch.trips (
                            id, company_id, created_at, created_by, updated_at, updated_by, branch_id, code, kind,
                            status, planned_start_at, planned_end_at)
                        values (:id, :companyId, :now, :actorId, :now, :actorId, :branchId, :code, :kind, :status,
                            :plannedStartAt, :plannedEndAt)""")
                .param("id", trip.id())
                .param("companyId", trip.companyId())
                .param("now", Timestamp.from(trip.updatedAt()))
                .param("actorId", actorId)
                .param("branchId", trip.branchId())
                .param("code", trip.code())
                .param("kind", trip.kind().name())
                .param("status", trip.status().name())
                .param("plannedStartAt", timestamp(trip.plannedStartAt()))
                .param("plannedEndAt", timestamp(trip.plannedEndAt()))
                .update();
        announce(trip.companyId(), trip.id());
    }

    public void insertStop(UUID companyId, StopRow stop, Instant now, @Nullable UUID actorId) {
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

    public void insertTask(UUID companyId, TaskRow task, Instant now, @Nullable UUID actorId) {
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
            UUID companyId, TaskRow task, @Nullable UUID originEventId, Instant now, @Nullable UUID actorId) {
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

    public Optional<TripRow> findById(UUID companyId, UUID tripId) {
        return jdbc.sql("select " + TRIP_COLUMNS + " from dispatch.trips where company_id = :companyId and id = :id")
                .param("companyId", companyId)
                .param("id", tripId)
                .query(TripStore::mapTrip)
                .optional();
    }

    public Optional<TripRow> findByIdForUpdate(UUID companyId, UUID tripId) {
        return jdbc.sql("select " + TRIP_COLUMNS
                        + " from dispatch.trips where company_id = :companyId and id = :id for update")
                .param("companyId", companyId)
                .param("id", tripId)
                .query(TripStore::mapTrip)
                .optional();
    }

    /** Chuyến chưa kết thúc của tài xế, kể cả chuyến đã chuyển xe còn chờ km cuối. */
    public List<TripRow> findOpenOfDriver(UUID companyId, UUID driverUserId) {
        return jdbc.sql("select " + TRIP_COLUMNS + """
                         from dispatch.trips
                        where company_id = :companyId and driver_user_id = :userId
                          and status not in ('COMPLETED','CANCELLED')
                        order by code""")
                .param("companyId", companyId)
                .param("userId", driverUserId)
                .query(TripStore::mapTrip)
                .list();
    }

    /** BR-19: lọc theo {@code driver_user_id} (Đ-27); cùng tập trạng thái với {@code TripStatus.isWithDriver}. */
    public List<TripRow> findVisibleToDriver(UUID companyId, UUID driverUserId, Instant historyFrom) {
        return jdbc.sql("select " + TRIP_COLUMNS + """
                         from dispatch.trips
                        where company_id = :companyId and driver_user_id = :userId
                          and (status in ('DISPATCHED','ACCEPTED','IN_PROGRESS','TRANSFERRED')
                               or (status = 'COMPLETED' and completed_at >= :historyFrom))
                        order by planned_start_at nulls last, code""")
                .param("companyId", companyId)
                .param("userId", driverUserId)
                .param("historyFrom", Timestamp.from(historyFrom))
                .query(TripStore::mapTrip)
                .list();
    }

    public List<StopRow> findStops(UUID companyId, UUID tripId) {
        return jdbc.sql("""
                        select id, trip_id, seq, actual_seq, location_id, address_text, ST_Y(geo::geometry) as lat,
                               ST_X(geo::geometry) as lng, geofence_radius_m, status, arrived_at, work_started_at,
                               done_at, departed_at, handled_by, geofence_mismatch, skip_reason_code
                        from dispatch.stops
                        where company_id = :companyId and trip_id = :tripId
                        order by seq""")
                .param("companyId", companyId)
                .param("tripId", tripId)
                .query(TripStore::mapStop)
                .list();
    }

    public Optional<StopRow> findStop(UUID companyId, UUID tripId, UUID stopId) {
        return jdbc.sql("""
                        select id, trip_id, seq, actual_seq, location_id, address_text, ST_Y(geo::geometry) as lat,
                               ST_X(geo::geometry) as lng, geofence_radius_m, status, arrived_at, work_started_at,
                               done_at, departed_at, handled_by, geofence_mismatch, skip_reason_code
                        from dispatch.stops
                        where company_id = :companyId and trip_id = :tripId and id = :stopId""")
                .param("companyId", companyId)
                .param("tripId", tripId)
                .param("stopId", stopId)
                .query(TripStore::mapStop)
                .optional();
    }

    public List<TaskRow> findTasks(UUID companyId, UUID tripId) {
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
                .query((rs, rowNum) -> new TaskRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("stop_id", UUID.class),
                        rs.getObject("order_id", UUID.class),
                        rs.getObject("order_point_id", UUID.class),
                        StopTaskStatus.valueOf(rs.getString("status")),
                        instant(rs, "completed_at"),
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

    public List<ListedTrip> list(UUID companyId, TripFilter filter, int page, int size) {
        return filtered(
                        "select coalesce(planned_start_at, started_at, created_at) as reference_at, " + TRIP_COLUMNS
                                + LIST_FILTER + " order by reference_at, code limit :limit offset :offset",
                        companyId,
                        filter)
                .param("limit", size)
                .param("offset", (long) page * size)
                .query((rs, n) -> new ListedTrip(
                        mapTrip(rs, n), rs.getTimestamp("reference_at").toInstant()))
                .list();
    }

    private JdbcClient.StatementSpec filtered(String sql, UUID companyId, TripFilter filter) {
        var status = filter.status();
        var code = filter.code();
        return jdbc.sql(sql)
                .param("companyId", companyId)
                .param("status", status == null ? null : status.name())
                .param("code", code == null ? null : "%" + code.replaceAll("([\\\\%_])", "\\\\$1") + "%")
                .param("from", timestamp(filter.from()))
                .param("to", timestamp(filter.to()));
    }

    public long count(UUID companyId, TripFilter filter) {
        return filtered("select count(*)" + LIST_FILTER, companyId, filter)
                .query(Long.class)
                .single();
    }

    /**
     * Sửa chuyến.
     *
     * @param contentChanged điểm hoặc việc đổi: giấy vận tải sang phiên bản mới
     */
    public void applyEdit(
            UUID companyId,
            UUID tripId,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt,
            boolean contentChanged,
            Instant now,
            UUID actorId) {
        jdbc.sql("""
                        update dispatch.trips
                        set planned_start_at = :start, planned_end_at = :end,
                            waybill_version = waybill_version + :bump, updated_at = :now, updated_by = :actorId,
                            version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("start", timestamp(plannedStartAt))
                .param("end", timestamp(plannedEndAt))
                .param("bump", contentChanged ? 1 : 0)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
        announce(companyId, tripId);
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

    /** @param late xe đã chạy khi huỷ */
    public void markCancelled(UUID companyId, UUID tripId, boolean late, Instant now, UUID actorId) {
        jdbc.sql("""
                        update dispatch.trips
                        set status = 'CANCELLED', cancelled_at = :now, late_cancel = :late, updated_at = :now,
                            updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("late", late)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
        announce(companyId, tripId);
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

    /** Gán xe và tài xế; nội dung giấy vận tải đổi nên tăng {@code waybill_version} (Đ-37). */
    public void assign(
            UUID companyId,
            UUID tripId,
            UUID vehicleId,
            @Nullable UUID trailerId,
            UUID driverId,
            UUID driverUserId,
            Instant now,
            @Nullable UUID actorId) {
        jdbc.sql("""
                        update dispatch.trips
                        set vehicle_id = :vehicleId, trailer_id = :trailerId, driver_id = :driverId,
                            driver_user_id = :driverUserId, waybill_version = waybill_version + 1,
                            updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("vehicleId", vehicleId)
                .param("trailerId", trailerId)
                .param("driverId", driverId)
                .param("driverUserId", driverUserId)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
        announce(companyId, tripId);
    }

    /** @param resources chuyến lúc ghi: xe, rơ-moóc, tài xế được lưu vào lịch sử */
    public void insertAssignment(
            UUID companyId,
            UUID tripId,
            String action,
            TripRow resources,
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
            TripRow resources,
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

    public void markDispatched(UUID companyId, UUID tripId, Instant now, UUID actorId) {
        setStatus(companyId, tripId, TripStatus.DISPATCHED, now, now, actorId);
    }

    /** Về nháp: bỏ mốc gửi và đã xem để lần gửi sau tính lại. */
    public void markRecalled(UUID companyId, UUID tripId, Instant now, UUID actorId) {
        setStatus(companyId, tripId, TripStatus.DRAFT, null, now, actorId);
    }

    private void setStatus(
            UUID companyId, UUID tripId, TripStatus status, @Nullable Instant dispatchedAt, Instant now, UUID actorId) {
        jdbc.sql("""
                        update dispatch.trips
                        set status = :status, dispatched_at = :dispatchedAt, first_seen_at = null, accepted_at = null,
                            updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("status", status.name())
                .param("dispatchedAt", timestamp(dispatchedAt))
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
        announce(companyId, tripId);
    }

    public void markSeen(UUID companyId, UUID tripId, Instant seenAt, Instant now) {
        jdbc.sql("""
                        update dispatch.trips
                        set first_seen_at = :seenAt, updated_at = :now, version = version + 1
                        where company_id = :companyId and id = :id and first_seen_at is null""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("seenAt", Timestamp.from(seenAt))
                .param("now", Timestamp.from(now))
                .update();
        announce(companyId, tripId);
    }

    public void markAccepted(UUID companyId, UUID tripId, Instant acceptedAt, Instant now, UUID actorId) {
        jdbc.sql("""
                        update dispatch.trips
                        set status = 'ACCEPTED', accepted_at = :acceptedAt,
                            first_seen_at = coalesce(first_seen_at, :acceptedAt),
                            updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("acceptedAt", Timestamp.from(acceptedAt))
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
        announce(companyId, tripId);
    }

    /** BR-29: về nháp và bỏ gán tài xế; giấy vận tải đổi người lái nên sang phiên bản mới. */
    public void markRejected(UUID companyId, UUID tripId, Instant now, UUID actorId) {
        jdbc.sql("""
                        update dispatch.trips
                        set status = 'DRAFT', driver_id = null, driver_user_id = null, dispatched_at = null,
                            first_seen_at = null, accepted_at = null, waybill_version = waybill_version + 1,
                            updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
        announce(companyId, tripId);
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

    public Optional<DispatchApi.ActiveVehicle> activeVehicleOf(UUID companyId, UUID driverUserId) {
        return jdbc.sql("""
                        select id, vehicle_id from dispatch.trips
                        where company_id = :companyId and driver_user_id = :userId and vehicle_id is not null
                          and status in ('ACCEPTED', 'IN_PROGRESS')
                        order by (status = 'IN_PROGRESS') desc, updated_at desc limit 1""")
                .param("companyId", companyId)
                .param("userId", driverUserId)
                .query((rs, rowNum) -> new DispatchApi.ActiveVehicle(
                        rs.getObject("id", UUID.class), rs.getObject("vehicle_id", UUID.class)))
                .optional();
    }

    /** Chuyến gắn cho sự cố/SOS: đang chạy, rồi chuyến đã chuyển xe chưa kết thúc, rồi mới chuyến đã nhận. */
    public Optional<DispatchApi.ActiveVehicle> incidentVehicleOf(UUID companyId, UUID driverUserId) {
        return jdbc.sql("""
                        select id, vehicle_id from dispatch.trips
                        where company_id = :companyId and driver_user_id = :userId and vehicle_id is not null
                          and status in ('IN_PROGRESS', 'TRANSFERRED', 'ACCEPTED')
                        order by case status when 'IN_PROGRESS' then 0 when 'TRANSFERRED' then 1 else 2 end,
                                 updated_at desc
                        limit 1""")
                .param("companyId", companyId)
                .param("userId", driverUserId)
                .query((rs, rowNum) -> new DispatchApi.ActiveVehicle(
                        rs.getObject("id", UUID.class), rs.getObject("vehicle_id", UUID.class)))
                .optional();
    }

    public boolean hasTripInProgress(UUID companyId, UUID driverUserId) {
        return jdbc.sql("""
                        select exists (select 1 from dispatch.trips
                                       where company_id = :companyId and driver_user_id = :userId
                                         and status in ('IN_PROGRESS','TRANSFERRED'))""")
                .param("companyId", companyId)
                .param("userId", driverUserId)
                .query(Boolean.class)
                .single();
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

    /** Chuyến cũ sang {@code TRANSFERRED}; giấy vận tải sang phiên bản mới vì điểm đổi. */
    public void markTransferred(UUID companyId, UUID tripId, Instant now, UUID actorId) {
        jdbc.sql("""
                        update dispatch.trips
                        set status = 'TRANSFERRED', waybill_version = waybill_version + 1, updated_at = :now,
                            updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
        announce(companyId, tripId);
    }

    /** Liên kết chuyến mới với chuyến gốc (BR-26). */
    public void setTransferredFrom(UUID companyId, UUID newTripId, UUID fromTripId) {
        jdbc.sql(
                        "update dispatch.trips set transferred_from_trip_id = :from where company_id = :companyId and id = :id")
                .param("companyId", companyId)
                .param("id", newTripId)
                .param("from", fromTripId)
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
            TaskRow task,
            @Nullable Instant changedAt) {

        public OrderTask(UUID tripId, TripStatus tripStatus, TaskRow task) {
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

    /** Chuyến nhận hàng từ xe hỏng (BR-26): hàng của nó có thể đang nằm trên xe cũ. */
    public boolean isTransferTarget(UUID companyId, UUID tripId) {
        return jdbc.sql("""
                        select exists (
                            select 1 from dispatch.trips
                            where company_id = :companyId and id = :id and transferred_from_trip_id is not null)""")
                .param("companyId", companyId)
                .param("id", tripId)
                .query(Boolean.class)
                .single();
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

    /** Nội dung chuyến đổi: máy tài xế tải lại theo {@code updated_at}, giấy vận tải sang phiên bản mới. */
    public void touch(UUID companyId, UUID tripId, Instant now) {
        jdbc.sql("""
                        update dispatch.trips
                        set waybill_version = waybill_version + 1, updated_at = :now, updated_by = null,
                            version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("now", Timestamp.from(now))
                .update();
        announce(companyId, tripId);
    }

    /** Mốc giờ của tài xế đổi: cập nhật {@code updated_at} để con trỏ đồng bộ thấy, không tăng {@code waybill_version}. */
    public void touchProgress(UUID companyId, UUID tripId, Instant now, @Nullable UUID actorId) {
        jdbc.sql("""
                        update dispatch.trips
                        set updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
        announce(companyId, tripId);
    }

    public void markStarted(
            UUID companyId,
            UUID tripId,
            @Nullable BigDecimal odometerStartKm,
            Instant startedAt,
            Instant now,
            UUID actorId) {
        jdbc.sql("""
                        update dispatch.trips
                        set status = 'IN_PROGRESS',
                            started_at = coalesce(started_at, :startedAt),
                            accepted_at = coalesce(accepted_at, :startedAt),
                            first_seen_at = coalesce(first_seen_at, :startedAt),
                            odometer_start_km = :odometerStartKm,
                            updated_at = :now,
                            updated_by = :actorId,
                            version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("startedAt", Timestamp.from(startedAt))
                .param("odometerStartKm", odometerStartKm, java.sql.Types.NUMERIC)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
        announce(companyId, tripId);
    }

    /** Nhà xe và biển số của chuyến thuê ngoài; trống với chuyến xe công ty. */
    public record Carrier(
            @Nullable UUID carrierId,
            @Nullable String plate,
            @Nullable String driverName,
            @Nullable String driverPhone) {}

    public Carrier findCarrier(UUID companyId, UUID tripId) {
        return jdbc.sql("""
                        select carrier_id, carrier_plate, carrier_driver_name, carrier_driver_phone
                        from dispatch.trips where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .query((rs, rowNum) -> new Carrier(
                        rs.getObject("carrier_id", UUID.class),
                        rs.getString("carrier_plate"),
                        rs.getString("carrier_driver_name"),
                        rs.getString("carrier_driver_phone")))
                .single();
    }

    /** Chỉ cho chuyến thuê ngoài; không tăng {@code version} vì người gọi đã khoá và tăng ở bước khác. */
    public void setCarrier(UUID companyId, UUID tripId, Carrier carrier) {
        jdbc.sql("""
                        update dispatch.trips
                        set carrier_id = :carrierId, carrier_plate = :plate, carrier_driver_name = :driverName,
                            carrier_driver_phone = :driverPhone
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("carrierId", carrier.carrierId())
                .param("plate", carrier.plate())
                .param("driverName", carrier.driverName())
                .param("driverPhone", carrier.driverPhone())
                .update();
    }

    /** {@code null} khi chưa kết thúc hoặc đồng hồ hỏng. */
    public @Nullable BigDecimal findOdometerEndKm(UUID companyId, UUID tripId) {
        return jdbc.sql("select odometer_end_km from dispatch.trips where company_id = :companyId and id = :id")
                .param("companyId", companyId)
                .param("id", tripId)
                .query((rs, rowNum) -> java.util.Optional.ofNullable(rs.getBigDecimal("odometer_end_km")))
                .optional()
                .flatMap(v -> v)
                .orElse(null);
    }

    /** Chuyến thuộc ít nhất một kỳ đối soát đang chốt (BR-22, BR-24, Đ-43). */
    public boolean isPeriodLocked(UUID companyId, UUID tripId) {
        return jdbc.sql("""
                        select coalesce(cardinality(locked_period_ids), 0) > 0
                        from dispatch.trips where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .query(Boolean.class)
                .optional()
                .orElse(false);
    }

    public void lockTripsForPeriod(UUID companyId, UUID periodId, List<UUID> tripIds) {
        if (tripIds.isEmpty()) {
            return;
        }
        jdbc.sql("""
                        update dispatch.trips
                        set locked_period_ids = array_append(array_remove(locked_period_ids, :periodId), :periodId)
                        where company_id = :companyId and id in (:tripIds)""")
                .param("periodId", periodId)
                .param("companyId", companyId)
                .param("tripIds", tripIds)
                .update();
    }

    public void unlockTripsForPeriod(UUID companyId, UUID periodId, List<UUID> tripIds) {
        if (tripIds.isEmpty()) {
            return;
        }
        jdbc.sql("""
                        update dispatch.trips
                        set locked_period_ids = array_remove(locked_period_ids, :periodId)
                        where company_id = :companyId and id in (:tripIds)""")
                .param("periodId", periodId)
                .param("companyId", companyId)
                .param("tripIds", tripIds)
                .update();
    }

    /** Áp lần sửa đồng hồ km sau khi chuyến đã hoàn thành (BR-22). */
    public void applyOdometerCorrection(
            UUID companyId,
            UUID tripId,
            vn.anlogistics.tms.dispatch.domain.CorrectionField field,
            BigDecimal newKm,
            Instant now,
            UUID actorId) {
        String column = field == vn.anlogistics.tms.dispatch.domain.CorrectionField.ODOMETER_START
                ? "odometer_start_km"
                : "odometer_end_km";
        jdbc.sql("update dispatch.trips set "
                        + column
                        + " = :km, updated_at = :now, updated_by = :actorId, version = version + 1"
                        + " where company_id = :companyId and id = :id")
                .param("km", newKm, java.sql.Types.NUMERIC)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .param("companyId", companyId)
                .param("id", tripId)
                .update();
        announce(companyId, tripId);
    }

    /** Áp lần sửa mốc giờ hoặc người bốc xếp tại điểm dừng sau khi chuyến đã hoàn thành (BR-22). */
    public void applyStopFieldCorrection(
            UUID companyId,
            UUID tripId,
            UUID stopId,
            vn.anlogistics.tms.dispatch.domain.CorrectionField field,
            String normalizedValue,
            Instant now,
            UUID actorId) {
        if (field == vn.anlogistics.tms.dispatch.domain.CorrectionField.HANDLED_BY) {
            jdbc.sql("""
                            update dispatch.stops
                            set handled_by = :val, updated_at = :now, updated_by = :actorId, version = version + 1
                            where company_id = :companyId and trip_id = :tripId and id = :stopId""")
                    .param("val", normalizedValue)
                    .param("now", Timestamp.from(now))
                    .param("actorId", actorId)
                    .param("companyId", companyId)
                    .param("tripId", tripId)
                    .param("stopId", stopId)
                    .update();
        } else {
            String column = switch (field) {
                case ARRIVED_AT -> "arrived_at";
                case WORK_STARTED_AT -> "work_started_at";
                case DONE_AT -> "done_at";
                case DEPARTED_AT -> "departed_at";
                default -> throw new IllegalArgumentException("Unsupported stop field: " + field);
            };
            Timestamp ts = Timestamp.from(Instant.parse(normalizedValue));
            jdbc.sql("update dispatch.stops set "
                            + column
                            + " = :ts, updated_at = :now, updated_by = :actorId, version = version + 1"
                            + " where company_id = :companyId and trip_id = :tripId and id = :stopId")
                    .param("ts", ts)
                    .param("now", Timestamp.from(now))
                    .param("actorId", actorId)
                    .param("companyId", companyId)
                    .param("tripId", tripId)
                    .param("stopId", stopId)
                    .update();
            if (field == vn.anlogistics.tms.dispatch.domain.CorrectionField.DONE_AT) {
                jdbc.sql("""
                                update dispatch.stop_tasks
                                set completed_at = :ts, updated_at = :now, updated_by = :actorId, version = version + 1
                                where company_id = :companyId and stop_id = :stopId
                                  and status in ('DONE','DONE_WITH_ISSUES')""")
                        .param("ts", ts)
                        .param("now", Timestamp.from(now))
                        .param("actorId", actorId)
                        .param("companyId", companyId)
                        .param("stopId", stopId)
                        .update();
            }
        }
        touchProgress(companyId, tripId, now, actorId);
    }

    public void markCompleted(
            UUID companyId,
            UUID tripId,
            @Nullable BigDecimal odometerEndKm,
            Instant completedAt,
            Instant now,
            UUID actorId) {
        jdbc.sql("""
                        update dispatch.trips
                        set status = 'COMPLETED', completed_at = :completedAt, odometer_end_km = :odometerEndKm,
                            updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", tripId)
                .param("completedAt", Timestamp.from(completedAt))
                .param("odometerEndKm", odometerEndKm, java.sql.Types.NUMERIC)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
        announce(companyId, tripId);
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
                .param("arrivedAt", timestamp(snap.arrivedAt()))
                .param("workStartedAt", timestamp(snap.workStartedAt()))
                .param("doneAt", timestamp(snap.doneAt()))
                .param("departedAt", timestamp(snap.departedAt()))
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

    private static @Nullable Timestamp timestamp(@Nullable Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
        var value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static StopRow mapStop(ResultSet rs, int rowNum) throws SQLException {
        return new StopRow(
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
                instant(rs, "arrived_at"),
                instant(rs, "work_started_at"),
                instant(rs, "done_at"),
                instant(rs, "departed_at"),
                HandledBy.parse(rs.getString("handled_by")),
                rs.getBoolean("geofence_mismatch"),
                rs.getString("skip_reason_code"));
    }

    private static TripRow mapTrip(ResultSet rs, int rowNum) throws SQLException {
        return new TripRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("branch_id", UUID.class),
                rs.getString("code"),
                TripKind.valueOf(rs.getString("kind")),
                TripStatus.valueOf(rs.getString("status")),
                rs.getObject("vehicle_id", UUID.class),
                rs.getObject("trailer_id", UUID.class),
                rs.getObject("driver_id", UUID.class),
                rs.getObject("driver_user_id", UUID.class),
                instant(rs, "planned_start_at"),
                instant(rs, "planned_end_at"),
                instant(rs, "first_seen_at"),
                instant(rs, "started_at"),
                instant(rs, "completed_at"),
                rs.getBigDecimal("odometer_start_km"),
                rs.getInt("waybill_version"),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }
}
