package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.DispatchBoardQuery;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Dữ liệu màn hình điều phối trong ngày ({@code GET /dispatch-board?date=}): đơn chờ, chuyến, xe. Họ tên tài xế
 * không cache, không ghi log.
 */
@Component
public class DispatchBoardUseCase {

    public record BoardTripView(
            UUID id,
            String code,
            TripStatus status,
            @Nullable UUID vehicleId,
            @Nullable UUID trailerId,
            @Nullable UUID driverId,
            @Nullable String driverName,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt,
            @Nullable Instant firstSeenAt,
            int stopCount,
            int finishedStopCount,
            @Nullable String nextStopAddress,
            long version) {}

    public record WaitingOrderView(
            UUID id,
            String code,
            String status,
            @Nullable String customerName,
            @Nullable String cargoDescription,
            @Nullable BigDecimal totalWeightKg,
            @Nullable BigDecimal totalVolumeM3,
            @Nullable Integer totalPallets,
            @Nullable String pickupAddress,
            @Nullable String deliveryAddress) {}

    public record BoardVehicleView(UUID id, String plate, String kind, String availability) {}

    /** @param waitingTotal tổng số đơn chờ, có thể nhiều hơn số đơn trong {@code waitingOrders} */
    public record DispatchBoardView(
            LocalDate date,
            List<BoardTripView> trips,
            List<WaitingOrderView> waitingOrders,
            long waitingTotal,
            List<BoardVehicleView> vehicles) {}

    /** Đơn chờ hiện tối đa chừng này, cũ trước. */
    private static final int WAITING_LIMIT = 200;

    private final CompanyContext context;
    private final DispatchBoardQuery query;
    private final OrderApi orders;
    private final FleetApi fleet;
    private final MasterdataApi masterdata;
    private final Clock clock;

    DispatchBoardUseCase(
            CompanyContext context,
            DispatchBoardQuery query,
            OrderApi orders,
            FleetApi fleet,
            MasterdataApi masterdata,
            Clock clock) {
        this.clock = clock;
        this.context = context;
        this.query = query;
        this.orders = orders;
        this.fleet = fleet;
        this.masterdata = masterdata;
    }

    @RequiresPermission(Permission.TRIP_READ)
    @Transactional(readOnly = true)
    public DispatchBoardView handle(@Nullable LocalDate requested) {
        UUID companyId = context.requireCompanyId();
        // không chỉ ngày thì là hôm nay theo giờ Việt Nam
        LocalDate today = LocalDate.ofInstant(clock.instant(), BusinessTime.BUSINESS_ZONE);
        LocalDate date = requested != null ? requested : today;
        var from = date.atStartOfDay(BusinessTime.BUSINESS_ZONE).toInstant();
        var to = date.plusDays(1).atStartOfDay(BusinessTime.BUSINESS_ZONE).toInstant();

        Map<UUID, Optional<String>> driverNames = new HashMap<>();
        var trips = query.trips(companyId, from, to, date.equals(today)).stream()
                .map(t -> new BoardTripView(
                        t.id(),
                        t.code(),
                        t.status(),
                        t.vehicleId(),
                        t.trailerId(),
                        t.driverId(),
                        t.driverId() == null
                                ? null
                                : driverNames
                                        .computeIfAbsent(t.driverId(), id -> fleet.findDriverName(companyId, id))
                                        .orElse(null),
                        t.plannedStartAt(),
                        t.plannedEndAt(),
                        t.firstSeenAt(),
                        t.stopCount(),
                        t.finishedStopCount(),
                        t.nextStopAddress(),
                        t.version()))
                .toList();

        Map<UUID, Optional<String>> customers = new HashMap<>();
        var waiting = orders.waitingOrders(companyId, WAITING_LIMIT).stream()
                .map(o -> new WaitingOrderView(
                        o.id(),
                        o.code(),
                        o.status(),
                        customers
                                .computeIfAbsent(o.customerId(), id -> masterdata.findCustomerName(companyId, id))
                                .orElse(null),
                        o.cargoDescription(),
                        o.totalWeightKg(),
                        o.totalVolumeM3(),
                        o.totalPallets(),
                        address(companyId, o.pickupAddress(), o.pickupLocationId()),
                        address(companyId, o.deliveryAddress(), o.deliveryLocationId())))
                .toList();

        var vehicles = fleet.listVehicles(companyId).stream()
                .map(v -> new BoardVehicleView(v.id(), v.plate(), v.kind(), v.availability()))
                .toList();
        return new DispatchBoardView(date, trips, waiting, orders.countWaitingOrders(companyId), vehicles);
    }

    private @Nullable String address(UUID companyId, @Nullable String text, @Nullable UUID locationId) {
        if (text != null || locationId == null) {
            return text;
        }
        return masterdata
                .findLocation(companyId, locationId)
                .map(MasterdataApi.LocationInfo::addressText)
                .orElse(null);
    }
}
