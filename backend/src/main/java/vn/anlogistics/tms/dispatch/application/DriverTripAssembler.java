package vn.anlogistics.tms.dispatch.application;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTrip;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTripItem;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTripOperator;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTripOrder;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTripStop;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTripTask;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.CompanyProfiles;

/** Ghép chuyến của tài xế từ dữ liệu của {@code dispatch}, {@code order}, {@code masterdata}, {@code fleet}. */
@Component
class DriverTripAssembler {

    private final TripStore store;
    private final TripStopStore stopStore;
    private final OrderApi orders;
    private final MasterdataApi masterdata;
    private final FleetApi fleet;
    private final CompanyProfiles companies;

    DriverTripAssembler(
            TripStore store,
            TripStopStore stopStore,
            OrderApi orders,
            MasterdataApi masterdata,
            FleetApi fleet,
            CompanyProfiles companies) {
        this.store = store;
        this.stopStore = stopStore;
        this.orders = orders;
        this.masterdata = masterdata;
        this.fleet = fleet;
        this.companies = companies;
    }

    List<DriverTrip> assemble(UUID companyId, List<TripStore.TripRow> trips) {
        if (trips.isEmpty()) {
            return List.of();
        }
        var profile = companies.get(companyId);
        var operator = new DriverTripOperator(
                profile.name(), profile.transportLicenseNo(), profile.addressText(), profile.phone());
        return trips.stream().map(t -> assemble(companyId, t, operator)).toList();
    }

    private DriverTrip assemble(UUID companyId, TripStore.TripRow trip, DriverTripOperator operator) {
        var tasks = stopStore.findTasks(companyId, trip.id());
        var views = orders.dispatchViews(
                companyId,
                tasks.stream().map(TripStore.TaskRow::orderId).distinct().toList());
        Map<UUID, OrderApi.DispatchPoint> points = new HashMap<>();
        views.forEach(o ->
                Stream.concat(o.points().stream(), o.earlierPoints().stream()).forEach(p -> points.put(p.id(), p)));
        var stops = stopStore.findStops(companyId, trip.id()).stream()
                .sorted(Comparator.comparingInt(
                                (TripStore.StopRow s) -> s.actualSeq() != null ? s.actualSeq() : s.seq())
                        .thenComparingInt(TripStore.StopRow::seq))
                .map(s -> new DriverTripStop(
                        s.id(),
                        s.seq(),
                        s.actualSeq(),
                        s.addressText(),
                        s.lat(),
                        s.lng(),
                        s.geofenceRadiusM(),
                        s.status().name(),
                        s.arrivedAt(),
                        s.workStartedAt(),
                        s.departedAt(),
                        s.handledBy() != null ? s.handledBy().name() : null,
                        tasks.stream()
                                .filter(t -> t.stopId().equals(s.id()))
                                .map(t -> task(t, points.get(t.orderPointId())))
                                .toList()))
                .toList();
        // chuyến thuê ngoài không có xe, tài xế trong danh mục: lấy biển số và tên của nhà vận tải (giấy vận tải)
        UUID driverId = trip.driverId();
        var carrier = trip.kind() == TripKind.OUTSOURCED ? store.findCarrier(companyId, trip.id()) : null;
        return new DriverTrip(
                trip.id(),
                trip.code(),
                trip.status().name(),
                trip.waybillVersion(),
                trip.plannedStartAt(),
                trip.plannedEndAt(),
                trip.startedAt(),
                trip.completedAt(),
                trip.odometerStartKm(),
                operator,
                carrier != null ? carrier.plate() : plate(companyId, trip.vehicleId()),
                plate(companyId, trip.trailerId()),
                carrier != null
                        ? carrier.driverName()
                        : driverId == null
                                ? null
                                : fleet.findDriverName(companyId, driverId).orElse(null),
                views.stream().map(o -> order(companyId, o)).toList(),
                stops);
    }

    private static DriverTripTask task(TripStore.TaskRow task, OrderApi.@Nullable DispatchPoint point) {
        var proof = task.proof();
        // việc đã huỷ hoặc đã chuyển xe: tài xế này không còn cần người liên hệ (tab 7)
        boolean live = task.status() != StopTaskStatus.CANCELLED && task.status() != StopTaskStatus.TRANSFERRED;
        return new DriverTripTask(
                task.id(),
                task.orderId(),
                point == null ? null : point.type(),
                task.status().name(),
                task.completedAt(),
                task.recipientName(),
                proof.requiredPhotos(),
                proof.signatureRequired(),
                proof.documentPhotoRequired(),
                proof.recipientNameRequired(),
                proof.paperworkCollectRequired(),
                proof.palletReturnRequired(),
                point == null || !live ? null : point.contactName(),
                point == null || !live ? null : point.contactPhone(),
                point == null ? null : point.windowFrom(),
                point == null ? null : point.windowTo());
    }

    private DriverTripOrder order(UUID companyId, OrderApi.DispatchOrder order) {
        UUID contractId = order.contractId();
        return new DriverTripOrder(
                order.id(),
                order.code(),
                masterdata.findCustomerName(companyId, order.customerId()).orElse(null),
                contractId == null
                        ? null
                        : masterdata.findContractCode(companyId, contractId).orElse(null),
                order.cargoDescription(),
                order.totalWeightKg(),
                order.totalVolumeM3(),
                order.totalPackages(),
                order.items().stream()
                        .map(i -> new DriverTripItem(i.id(), i.name(), i.unit(), i.quantity(), i.weightKg()))
                        .toList());
    }

    private @Nullable String plate(UUID companyId, @Nullable UUID vehicleId) {
        return vehicleId == null
                ? null
                : fleet.findVehicle(companyId, vehicleId)
                        .map(FleetApi.VehicleInfo::plate)
                        .orElse(null);
    }
}
