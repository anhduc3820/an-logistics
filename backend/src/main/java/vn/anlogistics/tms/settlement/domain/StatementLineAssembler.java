package vn.anlogistics.tms.settlement.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;
import vn.anlogistics.tms.shared.events.execution.BillableFactsRecorded;
import vn.anlogistics.tms.shared.events.order.OrderCompleted;

/**
 * Ghép dữ liệu từ các sự kiện bất đồng bộ ({@code OrderCompleted}, {@code StopTaskCompleted}, {@code TripCompleted},
 * {@code BillableFactsRecorded}, {@code CorrectionApplied}, {@code PaperworkStatusChanged}, {@code OrderCancelled})
 * thành dòng bảng kê và tập cờ ({@code edited}, {@code backfilled}, {@code late_entry}) (ADR-13, Đ-07, Đ-08, Đ-43).
 */
public final class StatementLineAssembler {

    public record TripSnapshotInput(
            UUID tripId,
            @Nullable TripCompleted trip,
            int factsRevision,
            List<BillableFactsRecorded.Fact> facts,
            boolean edited,
            @Nullable String resolvedVehicleTypeName) {

        public TripSnapshotInput {
            facts = facts == null ? List.of() : List.copyOf(facts);
        }
    }

    public record OrderSnapshotInput(
            OrderCompleted order,
            @Nullable String cancelReasonCode,
            @Nullable Boolean cancelledLateOverride,
            List<StopTaskCompleted> stopTasks,
            @Nullable String paperworkStatus,
            @Nullable Instant paperworkReceivedAt,
            Map<UUID, String> locationNames) {

        public OrderSnapshotInput {
            stopTasks = stopTasks == null ? List.of() : List.copyOf(stopTasks);
            locationNames = locationNames == null ? Map.of() : Map.copyOf(locationNames);
        }
    }

    public record AssembledLine(
            @Nullable UUID latestTripId,
            StatementLineData data,
            List<String> flags,
            PeriodAssigner.AssignmentDates assignmentDates) {

        public AssembledLine {
            flags = List.copyOf(flags);
        }
    }

    /** Có bốc dỡ mà không ai ghi người bốc xếp (Đ-70). */
    static final String HANDLED_BY_MISSING = "handled_by_missing";

    private StatementLineAssembler() {}

    public static boolean shouldMaterialize(
            OrderCompleted order, @Nullable Boolean cancelledLateOverride, boolean alreadyExists) {
        if (alreadyExists) {
            return true;
        }
        boolean lateCancel = cancelledLateOverride != null ? cancelledLateOverride : order.lateCancel();
        if ("CANCELLED".equals(order.status()) && !lateCancel) {
            return false;
        }
        return true;
    }

    public static AssembledLine assemble(
            OrderSnapshotInput orderSnap, List<TripSnapshotInput> tripSnaps, boolean lateEntry) {
        var order = orderSnap.order();
        boolean lateCancel =
                orderSnap.cancelledLateOverride() != null ? orderSnap.cancelledLateOverride() : order.lateCancel();
        String orderStatus = orderSnap.cancelReasonCode() != null ? "CANCELLED" : order.status();

        var sortedTrips = new ArrayList<>(tripSnaps);
        sortedTrips.sort(Comparator.comparing(
                t -> t.trip() != null ? t.trip().completedAt() : Instant.EPOCH, Comparator.naturalOrder()));

        Map<UUID, TripSnapshotInput> tripsById = new LinkedHashMap<>();
        for (var t : sortedTrips) {
            tripsById.put(t.tripId(), t);
        }

        List<StatementLineData.TripSummary> tripSummaries = sortedTrips.stream()
                .filter(t -> t.trip() != null)
                .map(t -> {
                    var tc = Objects.requireNonNull(t.trip());
                    String plate = tc.vehiclePlate() != null ? tc.vehiclePlate() : tc.carrierPlate();
                    return new StatementLineData.TripSummary(
                            tc.tripId(),
                            tc.tripCode(),
                            tc.kind(),
                            plate,
                            t.resolvedVehicleTypeName(),
                            tc.completedAt(),
                            ordersOn(t.facts()));
                })
                .toList();

        TripSnapshotInput latestTripSnap = sortedTrips.isEmpty() ? null : sortedTrips.getLast();
        UUID latestTripId = latestTripSnap != null
                ? latestTripSnap.tripId()
                : (orderSnap.stopTasks().isEmpty()
                        ? null
                        : orderSnap.stopTasks().getLast().tripId());
        var latestSummary = tripSummaries.isEmpty() ? null : tripSummaries.getLast();

        Map<UUID, StopTaskCompleted> tasksByPoint = new HashMap<>();
        for (var st : orderSnap.stopTasks()) {
            tasksByPoint.merge(
                    st.orderPointId(),
                    st,
                    (prev, next) -> next.completedAt().isAfter(prev.completedAt()) ? next : prev);
        }

        Map<UUID, BillableFactsRecorded.Fact> stopWaitFacts = new HashMap<>();
        Map<UUID, BillableFactsRecorded.Fact> stopHandlingFacts = new HashMap<>();
        Map<UUID, String> stopHandledByFacts = new HashMap<>();
        Map<UUID, Instant> tripStopDeparted = new HashMap<>();

        BigDecimal totalKm = null;
        BigDecimal loadedKm = null;
        BigDecimal emptyKm = null;
        int overnightCount = 0;
        Integer orderStopCount = null;
        BigDecimal weightKg = order.totalWeightKg();
        BigDecimal volumeM3 = order.totalVolumeM3();
        Integer packages = order.totalPackages();
        Integer pallets = order.totalPallets();
        var factFlags = new LinkedHashSet<String>();
        var orderStopIds =
                orderSnap.stopTasks().stream().map(StopTaskCompleted::stopId).collect(Collectors.toSet());
        boolean edited = false;

        for (var ts : sortedTrips) {
            if (ts.edited()) {
                edited = true;
            }
            if (ts.trip() != null) {
                for (var s : ts.trip().stops()) {
                    if (s.departedAt() != null) {
                        tripStopDeparted.put(s.stopId(), s.departedAt());
                    }
                }
            }
            for (var f : ts.facts()) {
                // thiếu người bốc xếp là chuyện của từng điểm: không gắn vào đơn khác đi chung chuyến
                f.flags().stream()
                        .filter(flag -> !HANDLED_BY_MISSING.equals(flag) || orderStopIds.contains(f.stopId()))
                        .forEach(factFlags::add);
                if (f.flags().contains(LineFlags.EDITED)) {
                    edited = true;
                }
                if (f.orderId() == null && f.stopId() == null) {
                    switch (f.factType()) {
                        case "TOTAL_KM" -> totalKm = sumNullable(totalKm, f.valueNumeric());
                        case "LOADED_KM" -> loadedKm = sumNullable(loadedKm, f.valueNumeric());
                        case "EMPTY_KM" -> emptyKm = sumNullable(emptyKm, f.valueNumeric());
                        case "OVERNIGHT_COUNT" ->
                            overnightCount += f.valueNumeric() == null
                                    ? 0
                                    : f.valueNumeric().intValue();
                        default -> {}
                    }
                } else if (f.orderId() == null && f.stopId() != null) {
                    switch (f.factType()) {
                        case "WAIT_MIN" -> stopWaitFacts.put(f.stopId(), f);
                        case "HANDLING_MIN" -> stopHandlingFacts.put(f.stopId(), f);
                        case "HANDLED_BY" -> {
                            if (f.valueText() != null) {
                                stopHandledByFacts.put(f.stopId(), f.valueText());
                            }
                        }
                        default -> {}
                    }
                } else if (order.orderId().equals(f.orderId())) {
                    switch (f.factType()) {
                        case "STOP_COUNT" -> orderStopCount = sumIntNullable(orderStopCount, f.valueNumeric());
                        case "WEIGHT_KG" -> {
                            if (f.valueNumeric() != null) {
                                weightKg = f.valueNumeric();
                            }
                        }
                        case "VOLUME_M3" -> {
                            if (f.valueNumeric() != null) {
                                volumeM3 = f.valueNumeric();
                            }
                        }
                        case "PACKAGES" -> {
                            if (f.valueNumeric() != null) {
                                packages = f.valueNumeric().intValue();
                            }
                        }
                        case "PALLETS" -> {
                            if (f.valueNumeric() != null) {
                                pallets = f.valueNumeric().intValue();
                            }
                        }
                        default -> {}
                    }
                }
            }
        }

        var pickupPlaces = new ArrayList<String>();
        var deliveryPlaces = new ArrayList<String>();
        var stopDetails = new ArrayList<StatementLineData.StopDetail>();
        int redeliveryCustomer = 0;
        int redeliveryCompany = 0;
        Instant firstPickupDoneAt = null;
        Instant lastDeliveryDoneAt = null;
        boolean backfilled = orderSnap.stopTasks().stream().anyMatch(StopTaskCompleted::backfilled);

        var sortedPoints = order.points().stream()
                .sorted(Comparator.comparingInt(OrderCompleted.PointResult::seq)
                        .thenComparingInt(OrderCompleted.PointResult::attemptNo))
                .toList();

        for (var pt : sortedPoints) {
            if ("CANCELLED".equals(pt.result())) {
                continue;
            }
            String place = resolvePlace(pt, orderSnap.locationNames());
            if ("PICKUP".equals(pt.type())) {
                if (!place.isEmpty() && !pickupPlaces.contains(place)) {
                    pickupPlaces.add(place);
                }
            } else {
                if (!place.isEmpty() && !deliveryPlaces.contains(place)) {
                    deliveryPlaces.add(place);
                }
                if (pt.attemptNo() > 1) {
                    if ("CUSTOMER".equals(pt.failureParty())) {
                        redeliveryCustomer++;
                    } else {
                        redeliveryCompany++;
                    }
                }
            }

            var st = tasksByPoint.get(pt.orderPointId());
            UUID stopId = st != null ? st.stopId() : null;
            UUID tripId = st != null ? st.tripId() : latestTripId;
            var tripSnap = tripId != null ? tripsById.get(tripId) : null;
            var tc = tripSnap != null ? tripSnap.trip() : null;
            String tripCode = tc != null ? tc.tripCode() : null;
            String plate = tc != null ? (tc.vehiclePlate() != null ? tc.vehiclePlate() : tc.carrierPlate()) : null;

            Instant arrivedAt = st != null ? st.arrivedAt() : null;
            Instant workStartedAt = st != null ? st.workStartedAt() : null;
            Instant completedAt = st != null ? st.completedAt() : null;
            Instant departedAt = st != null && st.departedAt() != null
                    ? st.departedAt()
                    : (stopId != null ? tripStopDeparted.get(stopId) : null);

            // lấy hàng thất bại chưa phải là đã lấy hàng (Đ-63)
            boolean failedPickup = "PICKUP".equals(pt.type()) && "FAILED".equals(pt.result());
            if (completedAt != null && !failedPickup) {
                if ("PICKUP".equals(pt.type())) {
                    if (firstPickupDoneAt == null || completedAt.isBefore(firstPickupDoneAt)) {
                        firstPickupDoneAt = completedAt;
                    }
                } else if (lastDeliveryDoneAt == null || completedAt.isAfter(lastDeliveryDoneAt)) {
                    lastDeliveryDoneAt = completedAt;
                }
            }

            Integer waitMin = stopId != null && stopWaitFacts.containsKey(stopId)
                    ? roundMinutes(stopWaitFacts.get(stopId).valueNumeric())
                    : diffMinutes(arrivedAt, workStartedAt);
            Integer handlingMin = stopId != null && stopHandlingFacts.containsKey(stopId)
                    ? roundMinutes(stopHandlingFacts.get(stopId).valueNumeric())
                    : diffMinutes(workStartedAt, completedAt);
            String handledBy = stopId != null ? stopHandledByFacts.get(stopId) : null;
            var proofs = st == null
                    ? List.<StatementLineData.ProofRef>of()
                    : st.proofs().stream()
                            .map(p -> new StatementLineData.ProofRef(p.proofId(), p.kind(), p.s3Key()))
                            .toList();

            stopDetails.add(new StatementLineData.StopDetail(
                    pt.orderPointId(),
                    stopId,
                    tripId,
                    tripCode,
                    plate,
                    pt.type(),
                    pt.seq(),
                    pt.attemptNo(),
                    place,
                    arrivedAt,
                    workStartedAt,
                    completedAt,
                    departedAt,
                    waitMin,
                    handlingMin,
                    handledBy,
                    st != null ? st.recipientName() : null,
                    st != null ? st.status() : pt.result(),
                    st != null && st.backfilled(),
                    proofs,
                    st != null ? st.palletsDelivered() : null,
                    st != null ? st.palletsReturned() : null));
        }

        var flags = new ArrayList<String>(3);
        if (edited) {
            flags.add(LineFlags.EDITED);
        }
        if (backfilled) {
            flags.add(LineFlags.BACKFILLED);
        }
        if (lateEntry) {
            flags.add(LineFlags.LATE_ENTRY);
        }

        int finalStopCount = orderStopCount != null ? orderStopCount : stopDetails.size();
        Instant effectiveCompletedAt = lastDeliveryDoneAt != null ? lastDeliveryDoneAt : order.occurredAt();
        boolean outsourced = latestSummary != null && "OUTSOURCED".equals(latestSummary.kind());

        // Đơn không cần chứng từ gốc thì documents không phát PaperworkStatusChanged (BR-20, BR-23).
        String paperworkStatus = orderSnap.paperworkStatus() == null && Boolean.FALSE.equals(order.paperworkRequired())
                ? "NOT_REQUIRED"
                : orderSnap.paperworkStatus();

        var lineData = new StatementLineData(
                order.orderId(),
                order.code(),
                order.customerRef(),
                order.type(),
                orderStatus,
                effectiveCompletedAt,
                lateCancel,
                orderSnap.cancelReasonCode(),
                order.parentOrderId(),
                order.returnOfOrderId(),
                order.returnOrderIds(),
                latestTripId,
                latestSummary != null ? latestSummary.tripCode() : null,
                latestSummary != null ? latestSummary.kind() : null,
                outsourced,
                latestSummary != null ? latestSummary.vehiclePlate() : null,
                latestSummary != null ? latestSummary.vehicleTypeName() : null,
                tripSummaries,
                pickupPlaces,
                deliveryPlaces,
                finalStopCount,
                totalKm,
                loadedKm,
                emptyKm,
                overnightCount,
                weightKg,
                volumeM3,
                packages,
                pallets,
                redeliveryCustomer,
                redeliveryCompany,
                List.copyOf(factFlags),
                paperworkStatus,
                orderSnap.paperworkReceivedAt(),
                stopDetails);

        var dates = new PeriodAssigner.AssignmentDates(
                lastDeliveryDoneAt,
                firstPickupDoneAt,
                orderSnap.paperworkReceivedAt(),
                "NOT_REQUIRED".equals(paperworkStatus),
                order.occurredAt());

        return new AssembledLine(latestTripId, lineData, flags, dates);
    }

    /** Mỗi đơn trên chuyến có dữ kiện riêng; chưa có dữ kiện thì chưa biết. */
    private static @Nullable Integer ordersOn(List<BillableFactsRecorded.Fact> facts) {
        long orders = facts.stream()
                .map(BillableFactsRecorded.Fact::orderId)
                .filter(Objects::nonNull)
                .distinct()
                .count();
        return orders == 0 ? null : Math.toIntExact(orders);
    }

    private static String resolvePlace(OrderCompleted.PointResult pt, Map<UUID, String> locationNames) {
        if (pt.locationId() != null && locationNames.containsKey(pt.locationId())) {
            return locationNames.get(pt.locationId());
        }
        return pt.addressText() != null ? pt.addressText() : "";
    }

    private static @Nullable BigDecimal sumNullable(@Nullable BigDecimal a, @Nullable BigDecimal b) {
        if (b == null) {
            return a;
        }
        return a == null ? b : a.add(b);
    }

    private static @Nullable Integer sumIntNullable(@Nullable Integer a, @Nullable BigDecimal b) {
        if (b == null) {
            return a;
        }
        return (a == null ? 0 : a) + b.intValue();
    }

    private static @Nullable Integer roundMinutes(@Nullable BigDecimal value) {
        return value == null ? null : value.setScale(0, RoundingMode.HALF_UP).intValue();
    }

    private static @Nullable Integer diffMinutes(@Nullable Instant from, @Nullable Instant to) {
        if (from == null || to == null) {
            return null;
        }
        return Math.toIntExact(Math.round(Duration.between(from, to).toSeconds() / 60.0));
    }
}
