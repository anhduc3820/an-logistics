package vn.anlogistics.tms.dispatch.infrastructure;

import java.math.BigDecimal;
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
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.domain.HandledBy;
import vn.anlogistics.tms.dispatch.domain.ProofRequirements;
import vn.anlogistics.tms.dispatch.domain.StopMilestonePolicy;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.shared.LikePattern;
import vn.anlogistics.tms.shared.SseMessage;
import vn.anlogistics.tms.shared.SsePublisher;

/** Chuyến ({@code dispatch.trips}): đọc, khoá, ghi, và sửa số liệu sau khi hoàn thành. Điểm dừng và việc ở {@link TripStopStore}. */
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
                .param("code", code == null ? null : LikePattern.contains(code))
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

    static @Nullable Timestamp timestamp(@Nullable Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
        var value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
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
