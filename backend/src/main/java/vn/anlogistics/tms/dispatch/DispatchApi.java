package vn.anlogistics.tms.dispatch;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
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
            @Nullable Instant completedAt,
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
            String name,
            String unit,
            BigDecimal quantity,
            @Nullable BigDecimal weightKg) {}

    record DriverTripStop(
            UUID id,
            int seq,
            @Nullable String addressText,
            @Nullable Double lat,
            @Nullable Double lng,
            @Nullable Integer geofenceRadiusM,
            String status,
            List<DriverTripTask> tasks) {}

    /** @param type {@code PICKUP} hoặc {@code DELIVERY}; {@code null} khi điểm đã bị gỡ khỏi đơn */
    record DriverTripTask(
            UUID id,
            UUID orderId,
            @Nullable String type,
            String status,
            int requiredPhotos,
            boolean signatureRequired,
            boolean documentPhotoRequired,
            boolean recipientNameRequired,
            boolean paperworkCollectRequired,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo) {}
}
