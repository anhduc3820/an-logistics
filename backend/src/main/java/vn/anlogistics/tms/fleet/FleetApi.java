package vn.anlogistics.tms.fleet;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Giao diện công khai duy nhất của phân hệ fleet cho phân hệ khác (tab 1 § Cấu trúc bên trong một phân hệ). */
public interface FleetApi {

    record VehicleInfo(
            UUID id,
            @Nullable UUID branchId,
            String plate,
            String plateNormalized,
            String kind,
            UUID vehicleTypeId,
            @Nullable BigDecimal effectivePayloadKg,
            @Nullable BigDecimal effectiveGrossWeightKg,
            String availability,
            @Nullable UUID defaultDriverId,
            boolean archived) {}

    record DriverInfo(
            UUID id,
            @Nullable UUID branchId,
            UUID userId,
            String status,
            @Nullable UUID defaultVehicleId,
            boolean archived) {}

    record LicenseEligibility(
            boolean eligible,
            @Nullable String reasonCode,
            @Nullable String matchedClass) {}

    Optional<VehicleInfo> findVehicle(UUID companyId, UUID vehicleId);

    Optional<DriverInfo> findDriver(UUID companyId, UUID driverId);

    /** Xe chưa lưu trữ, theo biển số. */
    List<VehicleInfo> listVehicles(UUID companyId);

    /** Tài xế chưa lưu trữ. */
    List<DriverInfo> listDrivers(UUID companyId);

    /** Tên các giấy tờ bắt buộc của xe không còn hạn đến {@code lastDay} (BR-07, Đ-38). */
    List<String> missingAssignmentDocuments(UUID companyId, UUID vehicleId, LocalDate lastDay);

    /** Họ tên tài xế (đọc từ {@code identity}, Đ-14): in trên giấy vận tải (Đ-18). Không cache, không ghi log. */
    Optional<String> findDriverName(UUID companyId, UUID driverId);

    record DriverContact(String fullName, String phone) {}

    /**
     * Tên và số điện thoại theo tài khoản tài xế, để văn phòng gọi khi có SOS (Đ-66). Có cả khi hồ sơ tài xế đã lưu trữ.
     * Không cache, không ghi log.
     */
    Optional<DriverContact> findDriverContact(UUID companyId, UUID userId);

    boolean isDriverOnLeave(UUID companyId, UUID driverId, LocalDate fromDate, LocalDate toDate);

    LicenseEligibility checkLicenseEligibility(
            UUID companyId,
            UUID driverId,
            UUID vehicleId,
            @Nullable UUID trailerId,
            LocalDate tripStartDate,
            LocalDate tripEndDate);

    List<String> requiredLicenseClasses(UUID companyId, UUID vehicleId, @Nullable UUID trailerId, LocalDate onDate);
}
