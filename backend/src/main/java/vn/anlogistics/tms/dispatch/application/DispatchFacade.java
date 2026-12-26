package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.domain.DriverTripCursor;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;

/** Cài đặt {@link DispatchApi}. Chạy trong giao dịch của người gọi. */
@Component
class DispatchFacade implements DispatchApi {

    private final TripStore store;
    private final TripStopStore stopStore;
    private final DriverTripAssembler assembler;
    private final Clock clock;

    private final DriverTripActions actions;
    private final DriverStopActions stopActions;
    private final TripCompletion completion;

    DispatchFacade(
            TripStore store,
            TripStopStore stopStore,
            DriverTripAssembler assembler,
            DriverTripActions actions,
            DriverStopActions stopActions,
            TripCompletion completion,
            Clock clock) {
        this.actions = actions;
        this.stopActions = stopActions;
        this.completion = completion;
        this.store = store;
        this.stopStore = stopStore;
        this.assembler = assembler;
        this.clock = clock;
    }

    @Override
    public DriverTripsPage driverTrips(UUID companyId, UUID driverUserId, @Nullable String since, Instant historyFrom) {
        var cursor = since == null ? null : DriverTripCursor.parse(since);
        var next = DriverTripCursor.at(Instant.now(clock));
        var visible = store.findVisibleToDriver(companyId, driverUserId, historyFrom);
        var changed = visible.stream()
                .filter(t -> cursor == null || cursor.covers(t.updatedAt()))
                .toList();
        return new DriverTripsPage(
                assembler.assemble(companyId, changed),
                visible.stream().map(TripStore.TripRow::id).toList(),
                next.value());
    }

    @Override
    public Optional<TripCrew> tripCrew(UUID companyId, UUID tripId) {
        return store.findById(companyId, tripId)
                .map(t -> new TripCrew(t.kind() == TripKind.OUTSOURCED, t.driverId(), t.driverUserId()));
    }

    @Override
    public Optional<DriverTrip> driverTrip(UUID companyId, UUID driverUserId, UUID tripId, Instant historyFrom) {
        var visible = store.findVisibleToDriver(companyId, driverUserId, historyFrom).stream()
                .filter(t -> t.id().equals(tripId))
                .toList();
        return assembler.assemble(companyId, List.copyOf(visible)).stream().findFirst();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverActionResult markSeen(UUID companyId, UUID driverUserId, UUID tripId, Instant at) {
        return actions.see(companyId, driverUserId, tripId, at);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverActionResult accept(UUID companyId, UUID driverUserId, UUID tripId, Instant at) {
        return actions.accept(companyId, driverUserId, tripId, at);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverActionResult reject(
            UUID companyId, UUID driverUserId, UUID tripId, String reasonCode, @Nullable String note, Instant at) {
        return actions.reject(companyId, driverUserId, tripId, reasonCode, note, at);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverActionResult acknowledgeChange(UUID companyId, UUID driverUserId, UUID tripId) {
        return actions.acknowledge(companyId, driverUserId, tripId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverMilestoneOutcome startTrip(
            UUID companyId, Performer performer, UUID tripId, BigDecimal odometerStartKm, Instant at) {
        return stopActions.startTrip(companyId, performer, tripId, odometerStartKm, at);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverMilestoneOutcome completeTrip(
            UUID companyId, Performer performer, UUID tripId, @Nullable BigDecimal odometerEndKm, Instant at) {
        return completion.complete(companyId, performer, tripId, odometerEndKm, at);
    }

    @Override
    public java.util.Optional<BillableTrip> billableTrip(UUID companyId, UUID tripId) {
        return completion.billable(companyId, tripId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverMilestoneOutcome arriveStop(
            UUID companyId,
            Performer performer,
            UUID tripId,
            UUID stopId,
            @Nullable Double eventLat,
            @Nullable Double eventLon,
            int defaultGeofenceRadiusM,
            Instant at) {
        return stopActions.arriveStop(
                companyId, performer, tripId, stopId, eventLat, eventLon, defaultGeofenceRadiusM, at);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverMilestoneOutcome startStopWork(
            UUID companyId, Performer performer, UUID tripId, UUID stopId, String handledBy, Instant at) {
        return stopActions.startStopWork(companyId, performer, tripId, stopId, handledBy, at);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverMilestoneOutcome departStop(
            UUID companyId, Performer performer, UUID tripId, UUID stopId, Instant at) {
        return stopActions.departStop(companyId, performer, tripId, stopId, at);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverMilestoneOutcome skipStop(
            UUID companyId,
            Performer performer,
            UUID tripId,
            UUID stopId,
            String reasonCode,
            @Nullable String note,
            Instant at) {
        return stopActions.skipStop(companyId, performer, tripId, stopId, reasonCode, note, at);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverMilestoneOutcome reorderStops(
            UUID companyId,
            Performer performer,
            UUID tripId,
            List<UUID> stopIds,
            String reasonCode,
            @Nullable String note,
            Instant at) {
        return stopActions.reorderStops(companyId, performer, tripId, stopIds, reasonCode, note, at);
    }

    @Override
    public Optional<DriverTaskRequirements> findTaskRequirements(
            UUID companyId, Performer performer, UUID tripId, UUID stopId, UUID stopTaskId) {
        return stopActions.findTaskRequirements(companyId, performer, tripId, stopId, stopTaskId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DriverMilestoneOutcome completeTask(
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
            Instant at) {
        return stopActions.completeTask(
                companyId,
                performer,
                tripId,
                stopId,
                stopTaskId,
                recipientName,
                palletsDelivered,
                palletsReturned,
                paperworkCollected,
                proofs,
                at);
    }

    @Override
    public Optional<IssueTarget> findIssueTarget(
            UUID companyId, Performer performer, UUID tripId, UUID stopId, UUID stopTaskId) {
        return stopActions.findIssueTarget(companyId, performer, tripId, stopId, stopTaskId);
    }

    @Override
    public DriverMilestoneOutcome closeTaskWithResult(TaskResultInput input) {
        return stopActions.closeTaskWithResult(input);
    }

    @Override
    public Map<UUID, Short> photoRetentionOverrides(UUID companyId, Collection<UUID> stopTaskIds) {
        return stopStore.photoRetentionOverrides(companyId, stopTaskIds);
    }

    @Override
    public Map<UUID, Short> stopTasksPastShortRetention(UUID companyId, int defaultMonths, Instant now, int limit) {
        return stopStore.tasksPastShortRetention(companyId, defaultMonths, now, limit);
    }

    @Override
    public boolean hasTripInProgress(UUID companyId, UUID driverUserId) {
        return store.hasTripInProgress(companyId, driverUserId);
    }

    @Override
    public Optional<ActiveVehicle> activeVehicleOf(UUID companyId, UUID driverUserId) {
        return store.activeVehicleOf(companyId, driverUserId);
    }

    @Override
    public Optional<ActiveVehicle> incidentVehicleOf(UUID companyId, UUID driverUserId) {
        return store.incidentVehicleOf(companyId, driverUserId);
    }
}
