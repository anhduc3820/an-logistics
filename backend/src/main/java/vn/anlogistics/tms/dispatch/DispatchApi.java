package vn.anlogistics.tms.dispatch;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Giao diện công khai duy nhất của phân hệ dispatch cho phân hệ khác (tab 1 § Cấu trúc bên trong một phân hệ). */
public interface DispatchApi {

    /**
     * Chuyến tài xế được xem (BR-19, lọc theo {@code trips.driver_user_id}): chuyến đã gửi chưa kết thúc và chuyến
     * hoàn thành từ {@code historyFrom}. Có dữ liệu người liên hệ: không cache, không ghi log.
     *
     * @param since con trỏ của lần trước; {@code null} thì trả mọi chuyến được xem
     */
    DriverTripsPage driverTrips(UUID companyId, UUID driverUserId, @Nullable String since, Instant historyFrom);

    /** Rỗng khi chuyến không tồn tại hoặc tài xế không được xem (BR-19: không tiết lộ tồn tại). */
    Optional<DriverTrip> driverTrip(UUID companyId, UUID driverUserId, UUID tripId, Instant historyFrom);

    /** Kết quả áp một thao tác của tài xế. */
    enum DriverActionResult {
        APPLIED,
        /** Tiền điều kiện không còn đúng vì điều phối đã đổi (BR-16). */
        CONFLICT,
        /** Chuyến không tồn tại hoặc người gửi chưa từng được giao (BR-19). */
        NOT_ASSIGNED
    }

    /** Kết quả áp một mốc giờ hoặc hoàn thành việc tại điểm của tài xế (P11). */
    record DriverMilestoneOutcome(
            DriverActionResult result,
            boolean outOfOrder,
            boolean geofenceMismatch,
            @Nullable String rejectReason) {

        public static DriverMilestoneOutcome applied(boolean outOfOrder, boolean geofenceMismatch) {
            return new DriverMilestoneOutcome(DriverActionResult.APPLIED, outOfOrder, geofenceMismatch, null);
        }

        public static DriverMilestoneOutcome conflict() {
            return new DriverMilestoneOutcome(DriverActionResult.CONFLICT, false, false, null);
        }

        public static DriverMilestoneOutcome notAssigned() {
            return new DriverMilestoneOutcome(DriverActionResult.NOT_ASSIGNED, false, false, null);
        }

        public static DriverMilestoneOutcome rejected(String reasonCode) {
            return new DriverMilestoneOutcome(DriverActionResult.NOT_ASSIGNED, false, false, reasonCode);
        }
    }

    /**
     * Người ghi mốc của chuyến: tài xế (BR-19: phải từng được giao) hoặc văn phòng nhập bù (BR-18, không kiểm phân công,
     * đặt cờ {@code backfilled}).
     */
    sealed interface Performer {

        UUID userId();

        record Driver(UUID userId) implements Performer {}

        record Office(UUID userId) implements Performer {}
    }

    /** Xe và người lái của chuyến, để ghi sự kiện nhập bù; hai ID trống với chuyến thuê ngoài. */
    record TripCrew(
            boolean outsourced,
            @Nullable UUID driverId,
            @Nullable UUID driverUserId) {}

    Optional<TripCrew> tripCrew(UUID companyId, UUID tripId);

    /**
     * Các thao tác dưới đây chạy trong giao dịch của người gọi.
     *
     * @param at giờ trên máy tài xế lúc thao tác
     */
    DriverActionResult markSeen(UUID companyId, UUID driverUserId, UUID tripId, Instant at);

    DriverActionResult accept(UUID companyId, UUID driverUserId, UUID tripId, Instant at);

    /** Lý do bắt buộc (BR-29); người gọi kiểm mã thuộc nhóm {@code REJECT}. */
    DriverActionResult reject(
            UUID companyId, UUID driverUserId, UUID tripId, String reasonCode, @Nullable String note, Instant at);

    DriverActionResult acknowledgeChange(UUID companyId, UUID driverUserId, UUID tripId);

    DriverMilestoneOutcome startTrip(
            UUID companyId, Performer performer, UUID tripId, @Nullable BigDecimal odometerStartKm, Instant at);

    /**
     * Kết thúc chuyến (DRV-07, BR-14).
     *
     * @param odometerEndKm {@code null} khi đồng hồ hỏng
     */
    DriverMilestoneOutcome completeTrip(
            UUID companyId, Performer performer, UUID tripId, @Nullable BigDecimal odometerEndKm, Instant at);

    /** Số liệu chuyến đã chạy cho dữ kiện phát sinh (tab 2); chỉ gồm điểm không bị huỷ hay chuyển xe. */
    record BillableTrip(
            @Nullable UUID driverUserId,
            @Nullable BigDecimal odometerStartKm,
            @Nullable BigDecimal odometerEndKm,
            @Nullable UUID vehicleTypeId,
            @Nullable Instant startedAt,
            @Nullable Instant completedAt,
            List<BillableStop> stops,
            List<BillableOrder> orders) {}

    record BillableStop(
            UUID stopId,
            @Nullable Instant arrivedAt,
            @Nullable Instant workStartedAt,
            @Nullable String handledBy,
            List<BillableTask> tasks) {}

    /** @param handled hàng đã thật sự được bốc hoặc dỡ ({@code DONE}, {@code DONE_WITH_ISSUES}) */
    record BillableTask(
            UUID orderId, UUID orderPointId, @Nullable Instant completedAt, boolean handled) {}

    record BillableOrder(
            UUID orderId,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Integer packages,
            @Nullable Integer pallets,
            boolean hasReturnOrder,
            boolean lateCancel,
            java.util.Map<UUID, String> redeliveryParties) {}

    java.util.Optional<BillableTrip> billableTrip(UUID companyId, UUID tripId);

    DriverMilestoneOutcome arriveStop(
            UUID companyId,
            Performer performer,
            UUID tripId,
            UUID stopId,
            @Nullable Double eventLat,
            @Nullable Double eventLon,
            int defaultGeofenceRadiusM,
            Instant at);

    DriverMilestoneOutcome startStopWork(
            UUID companyId, Performer performer, UUID tripId, UUID stopId, String handledBy, Instant at);

    DriverMilestoneOutcome departStop(UUID companyId, Performer performer, UUID tripId, UUID stopId, Instant at);

    DriverMilestoneOutcome skipStop(
            UUID companyId,
            Performer performer,
            UUID tripId,
            UUID stopId,
            String reasonCode,
            @Nullable String note,
            Instant at);

    DriverMilestoneOutcome reorderStops(
            UUID companyId,
            Performer performer,
            UUID tripId,
            List<UUID> stopIds,
            String reasonCode,
            @Nullable String note,
            Instant at);

    record CompletedProofInput(UUID proofId, String kind, String s3Key) {}

    record DriverTaskRequirements(
            int requiredPhotos,
            boolean signatureRequired,
            boolean documentPhotoRequired,
            boolean recipientNameRequired) {}

    /**
     * Việc tại điểm mà tài xế báo ngoại lệ hoặc giao thất bại.
     *
     * @param taskType {@code PICKUP} hoặc {@code DELIVERY}; {@code null} khi điểm đã bị gỡ khỏi đơn
     */
    record IssueTarget(
            UUID orderId, @Nullable String taskType, String taskStatus, DriverTaskRequirements requirements) {}

    /** Rỗng khi chuyến, điểm, việc không tồn tại hoặc người gửi chưa từng được giao chuyến (BR-19). */
    Optional<IssueTarget> findIssueTarget(
            UUID companyId, Performer performer, UUID tripId, UUID stopId, UUID stopTaskId);

    /**
     * @param status {@code DONE_WITH_ISSUES} hoặc {@code FAILED}
     * @param failureParty bắt buộc khi {@code FAILED}
     */
    record TaskResultInput(
            UUID companyId,
            Performer performer,
            UUID tripId,
            UUID stopId,
            UUID stopTaskId,
            String status,
            @Nullable String failureParty,
            @Nullable String recipientName,
            @Nullable Integer palletsDelivered,
            @Nullable Integer palletsReturned,
            boolean paperworkCollected,
            List<CompletedProofInput> proofs,
            Instant at) {}

    /**
     * Kết thúc việc với ngoại lệ hoặc thất bại. Việc đã {@code DONE_WITH_ISSUES} và xe chưa rời điểm thì nhận thêm
     * ngoại lệ, không đổi trạng thái (BR-13: mỗi ngoại lệ một việc cần xử lý).
     */
    DriverMilestoneOutcome closeTaskWithResult(TaskResultInput input);

    Optional<DriverTaskRequirements> findTaskRequirements(
            UUID companyId, Performer performer, UUID tripId, UUID stopId, UUID stopTaskId);

    DriverMilestoneOutcome completeTask(
            UUID companyId,
            Performer performer,
            UUID tripId,
            UUID stopId,
            UUID stopTaskId,
            @Nullable String recipientName,
            @Nullable Integer palletsDelivered,
            @Nullable Integer palletsReturned,
            boolean paperworkCollected,
            List<CompletedProofInput> proofs,
            Instant at);

    /**
     * Đ-51: hạn lưu ảnh riêng (tháng) chép từ khách vào việc lúc gửi chuyến; việc không có hạn riêng không có trong kết
     * quả (dùng {@code retention.photo_months}).
     */
    Map<UUID, Short> photoRetentionOverrides(UUID companyId, Collection<UUID> stopTaskIds);

    /** Đ-51: việc có hạn riêng ngắn hơn {@code defaultMonths} và đã quá hạn riêng tính từ lúc hoàn thành. */
    Map<UUID, Short> stopTasksPastShortRetention(UUID companyId, int defaultMonths, Instant now, int limit);

    /** Tài xế đang có chuyến {@code IN_PROGRESS} hoặc {@code TRANSFERRED} không (BR-27). */
    boolean hasTripInProgress(UUID companyId, UUID driverUserId);

    /** Xe và chuyến đang chạy của tài xế (chuyến {@code ACCEPTED}, {@code IN_PROGRESS}); rỗng nếu không có (Đ-40). */
    Optional<ActiveVehicle> activeVehicleOf(UUID companyId, UUID driverUserId);

    /** Chuyến và xe gắn cho sự cố hoặc SOS, tính cả chuyến đã chuyển xe (Đ-19, Đ-41). */
    Optional<ActiveVehicle> incidentVehicleOf(UUID companyId, UUID driverUserId);

    record ActiveVehicle(UUID tripId, UUID vehicleId) {}

    /**
     * @param trips chuyến thay đổi kể từ {@code since}
     * @param visibleTripIds mọi chuyến đang được xem; máy tài xế bỏ bản sao không còn trong danh sách
     */
    record DriverTripsPage(List<DriverTrip> trips, List<UUID> visibleTripIds, String nextCursor) {}

    /** Một chuyến đủ để chạy và dựng giấy vận tải khi mất sóng (Đ-18). */
    record DriverTrip(
            UUID id,
            String code,
            String status,
            int waybillVersion,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt,
            @Nullable Instant startedAt,
            @Nullable Instant completedAt,
            @Nullable BigDecimal odometerStartKm,
            DriverTripOperator operator,
            @Nullable String vehiclePlate,
            @Nullable String trailerPlate,
            @Nullable String driverName,
            List<DriverTripOrder> orders,
            List<DriverTripStop> stops) {}

    /** Đơn vị kinh doanh vận tải. */
    record DriverTripOperator(
            String name,
            @Nullable String transportLicenseNo,
            @Nullable String addressText,
            @Nullable String phone) {}

    record DriverTripOrder(
            UUID id,
            String code,
            @Nullable String customerName,
            @Nullable String contractCode,
            @Nullable String cargoDescription,
            @Nullable BigDecimal totalWeightKg,
            @Nullable BigDecimal totalVolumeM3,
            @Nullable Integer totalPackages,
            List<DriverTripItem> items) {}

    record DriverTripItem(
            UUID id,
            String name,
            String unit,
            BigDecimal quantity,
            @Nullable BigDecimal weightKg) {}

    record DriverTripStop(
            UUID id,
            int seq,
            @Nullable Integer actualSeq,
            @Nullable String addressText,
            @Nullable Double lat,
            @Nullable Double lng,
            @Nullable Integer geofenceRadiusM,
            String status,
            @Nullable Instant arrivedAt,
            @Nullable Instant workStartedAt,
            @Nullable Instant departedAt,
            @Nullable String handledBy,
            List<DriverTripTask> tasks) {}

    /** @param type {@code PICKUP} hoặc {@code DELIVERY}; {@code null} khi điểm đã bị gỡ khỏi đơn */
    record DriverTripTask(
            UUID id,
            UUID orderId,
            @Nullable String type,
            String status,
            @Nullable Instant completedAt,
            @Nullable String recipientName,
            int requiredPhotos,
            boolean signatureRequired,
            boolean documentPhotoRequired,
            boolean recipientNameRequired,
            boolean paperworkCollectRequired,
            boolean palletReturnRequired,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo) {}
}
