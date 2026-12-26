package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.domain.Eligibility;
import vn.anlogistics.tms.dispatch.domain.EligibilityPolicy;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripLoad;
import vn.anlogistics.tms.dispatch.infrastructure.TripAssignmentStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Gom dữ liệu qua {@code OrderApi}, {@code FleetApi}, {@code MasterdataApi} cho {@link EligibilityPolicy}. */
@Component
class AssignmentCheck {

    /** Giờ dự kiến của chuyến; ngày nghiệp vụ theo giờ Việt Nam. */
    record Window(Instant start, Instant end) {

        LocalDate firstDay() {
            return LocalDate.ofInstant(start, BusinessTime.BUSINESS_ZONE);
        }

        LocalDate lastDay() {
            return LocalDate.ofInstant(end, BusinessTime.BUSINESS_ZONE);
        }
    }

    /** Dữ liệu của chuyến dùng chung khi xét nhiều xe, tài xế. */
    record Context(UUID companyId, Window window, EligibilityPolicy.TripFacts facts, Set<UUID> busy) {}

    /** Kết quả và câu giải thích cho từng mã. */
    record Checked(Eligibility result, Map<String, String> messages) {

        List<FieldViolation> reasons(String field) {
            return violations(field, result.reasons());
        }

        List<FieldViolation> warnings(String field) {
            return violations(field, result.warnings());
        }

        private List<FieldViolation> violations(String field, List<String> codes) {
            return codes.stream()
                    .map(code -> new FieldViolation(field, code, messages.getOrDefault(code, code)))
                    .toList();
        }
    }

    private static final Map<String, String> MESSAGES = Map.ofEntries(
            Map.entry("BODY_TYPE_MISMATCH", "Kiểu thùng không đúng yêu cầu của đơn"),
            Map.entry("VEHICLE_UNAVAILABLE", "Xe đang bảo dưỡng hoặc tạm ngưng"),
            Map.entry("LICENSE_EXPIRED", "GPLX không còn hạn đến ngày cuối chuyến"),
            Map.entry("LICENSE_CLASS_MISMATCH", "Hạng GPLX không phù hợp với xe"),
            Map.entry("MISSING_VEHICLE_WEIGHT", "Xe thiếu số liệu khối lượng để xét hạng GPLX"),
            Map.entry("DRIVER_SUSPENDED", "Tài xế đang tạm ngưng"),
            Map.entry("SCHEDULE_OVERLAP", "Trùng thời gian với chuyến khác"),
            Map.entry("NO_SHARE_CUSTOMER", "Có khách hàng không cho ghép chung"),
            Map.entry("MAX_CUSTOMERS_PER_TRIP", "Số khách trên chuyến vượt mức cho phép"),
            Map.entry("DRIVER_ON_LEAVE", "Tài xế có ngày nghỉ trong thời gian chuyến"));

    private final TripStopStore stopStore;
    private final TripAssignmentStore assignments;
    private final OrderApi orders;
    private final FleetApi fleet;
    private final MasterdataApi masterdata;

    private final SettingsApi settings;

    AssignmentCheck(
            TripStopStore stopStore,
            TripAssignmentStore assignments,
            OrderApi orders,
            FleetApi fleet,
            MasterdataApi masterdata,
            SettingsApi settings) {
        this.settings = settings;
        this.stopStore = stopStore;
        this.assignments = assignments;
        this.orders = orders;
        this.fleet = fleet;
        this.masterdata = masterdata;
    }

    /** Thiếu giờ dự kiến thì không xét được giấy tờ, lịch và ngày nghỉ (Đ-38). */
    static Window requireWindow(TripStore.TripRow trip) {
        Instant start = trip.plannedStartAt();
        Instant end = trip.plannedEndAt();
        if (start == null || end == null) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            start == null ? "plannedStartAt" : "plannedEndAt",
                            "TRIP_TIME_REQUIRED",
                            "Chuyến chưa có giờ dự kiến bắt đầu và kết thúc")));
        }
        return new Window(start, end);
    }

    Context context(TripStore.TripRow trip) {
        var window = requireWindow(trip);
        return new Context(
                trip.companyId(),
                window,
                facts(trip.companyId(), trip.id()),
                assignments.busyResources(trip.companyId(), trip.id(), window.start(), window.end()));
    }

    private EligibilityPolicy.TripFacts facts(UUID companyId, UUID tripId) {
        var tasks = stopStore.findTasks(companyId, tripId).stream()
                .filter(t -> t.status() != StopTaskStatus.CANCELLED && t.status() != StopTaskStatus.TRANSFERRED)
                .toList();
        var seqByStop = stopStore.findStops(companyId, tripId).stream()
                .collect(Collectors.toMap(TripStore.StopRow::id, TripStore.StopRow::seq));
        var views = orders.dispatchViews(
                companyId,
                tasks.stream().map(TripStore.TaskRow::orderId).distinct().toList());
        var pickups = new HashSet<UUID>();
        var cargo = new HashMap<UUID, TripLoad.Cargo>();
        var bodyTypes = new HashSet<String>();
        var noShare = new HashMap<UUID, Boolean>();
        for (var order : views) {
            order.points().stream().filter(p -> p.type().equals("PICKUP")).forEach(p -> pickups.add(p.id()));
            order.earlierPoints().stream()
                    .filter(p -> p.type().equals("PICKUP"))
                    .forEach(p -> pickups.add(p.id()));
            cargo.put(
                    order.id(), new TripLoad.Cargo(order.totalWeightKg(), order.totalVolumeM3(), order.totalPallets()));
            String bodyType = order.requiredBodyType();
            if (bodyType != null) {
                bodyTypes.add(bodyType);
            }
            noShare.computeIfAbsent(
                    order.customerId(),
                    id -> masterdata
                            .findCustomerProofRules(companyId, id)
                            .map(MasterdataApi.CustomerProofRules::noShare)
                            .orElse(false));
        }
        var visits = tasks.stream()
                .map(t -> new TripLoad.Visit(
                        seqByStop.getOrDefault(t.stopId(), 0),
                        t.orderId(),
                        pickups.contains(t.orderPointId()),
                        t.status() == StopTaskStatus.FAILED))
                .toList();
        return new EligibilityPolicy.TripFacts(
                TripLoad.peak(visits, cargo),
                bodyTypes,
                noShare,
                settings.get(companyId, SettingKey.DISPATCH_MAX_CUSTOMERS_PER_TRIP));
    }

    /** Có rơ-moóc thì sức chở, kiểu thùng lấy của rơ-moóc; giấy tờ và trạng thái xét cả hai (Đ-14). */
    Checked vehicle(Context context, FleetApi.VehicleInfo vehicle, FleetApi.@Nullable VehicleInfo trailer) {
        var carrier = trailer != null ? trailer : vehicle;
        var type = masterdata
                .findVehicleType(context.companyId(), carrier.vehicleTypeId())
                .orElse(null);
        var lastDay = context.window().lastDay();
        var missing = new ArrayList<>(fleet.missingAssignmentDocuments(context.companyId(), vehicle.id(), lastDay));
        boolean available = vehicle.availability().equals("AVAILABLE");
        boolean busy = context.busy().contains(vehicle.id());
        if (trailer != null) {
            missing.addAll(fleet.missingAssignmentDocuments(context.companyId(), trailer.id(), lastDay));
            available &= trailer.availability().equals("AVAILABLE");
            busy |= context.busy().contains(trailer.id());
        }
        Short pallets = type == null ? null : type.palletCapacity();
        var facts = new EligibilityPolicy.VehicleFacts(
                carrier.effectivePayloadKg(),
                type == null ? null : type.volumeM3(),
                pallets == null ? null : pallets.intValue(),
                type == null ? null : type.bodyType(),
                available,
                missing.isEmpty());
        var result = EligibilityPolicy.vehicle(facts, context.facts(), busy);

        var load = context.facts().peak();
        var messages = new HashMap<>(MESSAGES);
        BigDecimal payload = facts.payloadKg();
        messages.put(
                "OVER_CAPACITY",
                payload == null
                        ? "Xe chưa khai tải trọng"
                        : "Tải lớn nhất " + number(load.weightKg()) + " kg > tải trọng " + number(payload) + " kg");
        BigDecimal volume = facts.volumeM3();
        if (volume != null) {
            messages.put(
                    "OVER_VOLUME",
                    "Thể tích lớn nhất " + number(load.volumeM3()) + " m³ > thùng " + number(volume) + " m³");
        }
        messages.put(
                "DOCUMENT_EXPIRED",
                "Giấy tờ thiếu hoặc không còn hạn đến ngày cuối chuyến: " + String.join(", ", missing));
        messages.put("OVER_PALLET_CAPACITY", "Số pallet lớn nhất " + load.pallets() + " vượt sức chứa " + pallets);
        return new Checked(result, messages);
    }

    /** @param vehicle {@code null} khi chưa chọn xe: chưa xét được GPLX */
    Checked driver(
            Context context,
            FleetApi.DriverInfo driver,
            FleetApi.@Nullable VehicleInfo vehicle,
            FleetApi.@Nullable VehicleInfo trailer) {
        var window = context.window();
        String licenseReason = vehicle == null
                ? null
                : fleet.checkLicenseEligibility(
                                context.companyId(),
                                driver.id(),
                                vehicle.id(),
                                trailer == null ? null : trailer.id(),
                                window.firstDay(),
                                window.lastDay())
                        .reasonCode();
        var facts = new EligibilityPolicy.DriverFacts(
                driver.status().equals("SUSPENDED"),
                licenseReason,
                fleet.isDriverOnLeave(context.companyId(), driver.id(), window.firstDay(), window.lastDay()));
        return new Checked(EligibilityPolicy.driver(facts, context.busy().contains(driver.id())), MESSAGES);
    }

    /**
     * BR-07 rồi BR-08 cho lần gán đã chọn; không đạt thì 422.
     *
     * @return cảnh báo BR-09 của cả xe lẫn tài xế
     */
    List<FieldViolation> require(
            Context context,
            FleetApi.VehicleInfo vehicle,
            FleetApi.@Nullable VehicleInfo trailer,
            FleetApi.DriverInfo driver) {
        var vehicleCheck = vehicle(context, vehicle, trailer);
        if (!vehicleCheck.result().reasons().isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VEHICLE_NOT_ELIGIBLE, vehicleCheck.reasons("vehicleId"));
        }
        var driverCheck = driver(context, driver, vehicle, trailer);
        if (!driverCheck.result().reasons().isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.DRIVER_NOT_ELIGIBLE, driverCheck.reasons("driverId"));
        }
        var warnings = new ArrayList<>(vehicleCheck.warnings("vehicleId"));
        warnings.addAll(driverCheck.warnings("driverId"));
        return warnings;
    }

    /** Khoá xe, rơ-moóc, tài xế trước khi đọc lịch của chúng, để hai lần gán song song không bỏ sót nhau (BR-09). */
    void lockResources(UUID companyId, @Nullable UUID vehicleId, @Nullable UUID trailerId, @Nullable UUID driverId) {
        assignments.lockResources(
                companyId,
                Stream.of(Optional.ofNullable(vehicleId), Optional.ofNullable(trailerId), Optional.ofNullable(driverId))
                        .flatMap(Optional::stream)
                        .toList());
    }

    /** Kiểm lại xe và tài xế đang gán trên chuyến (Đ-38: khi sửa và khi gửi). */
    List<FieldViolation> requireAssigned(TripStore.TripRow trip) {
        UUID vehicleId = trip.vehicleId();
        UUID driverId = trip.driverId();
        UUID trailerId = trip.trailerId();
        if (vehicleId == null || driverId == null) {
            return List.of();
        }
        var companyId = trip.companyId();
        lockResources(companyId, vehicleId, trailerId, driverId);
        return require(
                context(trip),
                fleet.findVehicle(companyId, vehicleId).orElseThrow(),
                trailerId == null
                        ? null
                        : fleet.findVehicle(companyId, trailerId).orElseThrow(),
                fleet.findDriver(companyId, driverId).orElseThrow());
    }

    /**
     * Kiểm lại chuyến đã gán và đòi xác nhận cảnh báo BR-09 chưa ai xác nhận, khi sửa và khi gửi (Đ-38, Đ-64).
     *
     * @return mọi mã cảnh báo hiện có, để lưu cùng lần xác nhận; rỗng khi không có mã mới
     */
    List<String> requireAcknowledged(TripStore.TripRow trip, List<String> acknowledged) {
        return acknowledge(
                requireAssigned(trip), assignments.acknowledgedWarnings(trip.companyId(), trip.id()), acknowledged);
    }

    /** @param known mã đã xác nhận trước đây cho lần gán này */
    static List<String> acknowledge(List<FieldViolation> warnings, Set<String> known, List<String> acknowledged) {
        var codes = warnings.stream().map(FieldViolation::code).distinct().toList();
        var fresh = codes.stream().filter(code -> !known.contains(code)).toList();
        if (fresh.isEmpty()) {
            return List.of();
        }
        if (!acknowledged.containsAll(fresh)) {
            throw new BusinessRuleViolation(ErrorCode.WARNINGS_NOT_ACKNOWLEDGED, warnings);
        }
        return codes;
    }

    private static String number(BigDecimal value) {
        return NumberFormat.getNumberInstance(Locale.of("vi", "VN")).format(value);
    }
}
