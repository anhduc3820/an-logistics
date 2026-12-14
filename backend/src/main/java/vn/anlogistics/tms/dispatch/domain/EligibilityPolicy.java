package vn.anlogistics.tms.dispatch.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Điều kiện gán xe và tài xế (BR-07, BR-08, BR-09, Đ-06, Đ-16, Đ-38). Hàm thuần. */
public final class EligibilityPolicy {

    private EligibilityPolicy() {}

    /**
     * Xe sẽ chở hàng: với đầu kéo kéo rơ-moóc, tải, thể tích, pallet, kiểu thùng là của rơ-moóc, còn
     * {@code available} và {@code documentsValid} phải đúng với cả hai (Đ-14).
     */
    public record VehicleFacts(
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Integer palletCapacity,
            @Nullable String bodyType,
            boolean available,
            boolean documentsValid) {}

    /**
     * @param noShareByCustomer khách của các đơn trong chuyến và cờ "không ghép chung"
     * @param maxCustomers số khách tối đa trên một chuyến trước khi cảnh báo (Đ-48)
     */
    public record TripFacts(
            TripLoad peak, Set<String> requiredBodyTypes, Map<UUID, Boolean> noShareByCustomer, int maxCustomers) {}

    /**
     * @param licenseReason mã {@code fleet} trả khi GPLX không đạt ({@code LICENSE_EXPIRED},
     *     {@code LICENSE_CLASS_MISMATCH}, {@code MISSING_VEHICLE_WEIGHT}); {@code null} khi đạt hoặc chưa biết xe
     */
    public record DriverFacts(boolean suspended, @Nullable String licenseReason, boolean onLeave) {}

    public static Eligibility vehicle(VehicleFacts vehicle, TripFacts trip, boolean scheduleOverlap) {
        var reasons = new ArrayList<String>();
        var load = trip.peak();
        // thiếu tải trọng mà có hàng thì chặn; thiếu thể tích thùng thì không xét (Đ-38)
        if (load.weightKg().signum() > 0
                && (vehicle.payloadKg() == null || load.weightKg().compareTo(vehicle.payloadKg()) > 0)) {
            reasons.add("OVER_CAPACITY");
        }
        if (vehicle.volumeM3() != null && load.volumeM3().compareTo(vehicle.volumeM3()) > 0) {
            reasons.add("OVER_VOLUME");
        }
        if (trip.requiredBodyTypes().stream().anyMatch(type -> !type.equals(vehicle.bodyType()))) {
            reasons.add("BODY_TYPE_MISMATCH");
        }
        if (!vehicle.documentsValid()) {
            reasons.add("DOCUMENT_EXPIRED");
        }
        if (!vehicle.available()) {
            reasons.add("VEHICLE_UNAVAILABLE");
        }

        var warnings = new ArrayList<String>();
        if (scheduleOverlap) {
            warnings.add("SCHEDULE_OVERLAP");
        }
        if (trip.noShareByCustomer().size() > 1 && trip.noShareByCustomer().containsValue(true)) {
            warnings.add("NO_SHARE_CUSTOMER");
        }
        if (trip.noShareByCustomer().size() > trip.maxCustomers()) {
            warnings.add("MAX_CUSTOMERS_PER_TRIP");
        }
        Integer palletCapacity = vehicle.palletCapacity();
        if (palletCapacity != null && load.pallets() > palletCapacity) {
            warnings.add("OVER_PALLET_CAPACITY");
        }
        return Eligibility.of(reasons, warnings);
    }

    public static Eligibility driver(DriverFacts driver, boolean scheduleOverlap) {
        var reasons = new ArrayList<String>();
        String licenseReason = driver.licenseReason();
        if (licenseReason != null) {
            reasons.add(licenseReason);
        }
        if (driver.suspended()) {
            reasons.add("DRIVER_SUSPENDED");
        }
        var warnings = new ArrayList<String>();
        if (scheduleOverlap) {
            warnings.add("SCHEDULE_OVERLAP");
        }
        if (driver.onLeave()) {
            warnings.add("DRIVER_ON_LEAVE");
        }
        return Eligibility.of(reasons, warnings);
    }
}
