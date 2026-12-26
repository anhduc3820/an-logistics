package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverActionResult;
import vn.anlogistics.tms.dispatch.domain.DriverActionPolicy;
import vn.anlogistics.tms.dispatch.domain.DriverActionPolicy.Action;
import vn.anlogistics.tms.dispatch.domain.Trip;
import vn.anlogistics.tms.dispatch.domain.TripTransition;
import vn.anlogistics.tms.dispatch.infrastructure.TripAssignmentStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.TripAccepted;
import vn.anlogistics.tms.shared.events.dispatch.TripRejected;

/** Áp thao tác của tài xế lên chuyến, trong giao dịch của người gọi. */
@Component
class DriverTripActions {

    private final TripStore store;
    private final TripStopStore stopStore;
    private final TripAssignmentStore assignments;
    private final FleetApi fleet;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    DriverTripActions(
            TripStore store,
            TripStopStore stopStore,
            TripAssignmentStore assignments,
            FleetApi fleet,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.store = store;
        this.stopStore = stopStore;
        this.assignments = assignments;
        this.fleet = fleet;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    DriverActionResult see(UUID companyId, UUID driverUserId, UUID tripId, Instant at) {
        return act(companyId, driverUserId, tripId, Action.SEE, trip -> store.markSeen(companyId, tripId, at, now()));
    }

    DriverActionResult accept(UUID companyId, UUID driverUserId, UUID tripId, Instant at) {
        return act(companyId, driverUserId, tripId, Action.ACCEPT, trip -> {
            Trip.apply(trip.status(), trip.kind(), new TripTransition.Accept());
            Instant now = now();
            store.markAccepted(companyId, tripId, at, now, driverUserId);
            assignments.insertAssignment(companyId, tripId, "ACCEPTED", trip, null, null, at, driverUserId);
            events.publishEvent(new TripAccepted(ids.newId(), now, companyId, tripId, trip.code(), driverUserId));
            audit(companyId, "TRIP_ACCEPTED", trip, null, null);
        });
    }

    /** BR-29: chuyến về {@code DRAFT}, bỏ gán tài xế, giữ xe. */
    DriverActionResult reject(
            UUID companyId, UUID driverUserId, UUID tripId, String reasonCode, @Nullable String note, Instant at) {
        return act(companyId, driverUserId, tripId, Action.REJECT, trip -> {
            Trip.apply(trip.status(), trip.kind(), new TripTransition.Reject());
            Instant now = now();
            var before = TripViews.detail(store, stopStore, trip);
            store.markRejected(companyId, tripId, now, driverUserId);
            assignments.insertAssignment(companyId, tripId, "REJECTED", trip, reasonCode, note, at, driverUserId);
            events.publishEvent(
                    new TripRejected(ids.newId(), now, companyId, tripId, trip.code(), driverUserId, reasonCode));
            events.publishEvent(new AuditRecord(
                    companyId,
                    "TRIP_REJECTED",
                    "Trip",
                    tripId,
                    before,
                    TripViews.detail(
                            store, stopStore, store.findById(companyId, tripId).orElseThrow()),
                    reasonCode,
                    note));
        });
    }

    /** Đã xem thay đổi: chỉ cần sự kiện tài xế được lưu. */
    DriverActionResult acknowledge(UUID companyId, UUID driverUserId, UUID tripId) {
        return act(companyId, driverUserId, tripId, Action.ACKNOWLEDGE, trip -> {});
    }

    private DriverActionResult act(
            UUID companyId, UUID driverUserId, UUID tripId, Action action, Consumer<TripStore.TripRow> perform) {
        var found = store.findByIdForUpdate(companyId, tripId);
        if (found.isEmpty()) {
            return DriverActionResult.NOT_ASSIGNED;
        }
        var trip = found.get();
        boolean current = driverUserId.equals(trip.driverUserId());
        if (!current && !wasAssigned(companyId, tripId, driverUserId)) {
            return DriverActionResult.NOT_ASSIGNED;
        }
        return switch (DriverActionPolicy.decide(action, trip.status(), current)) {
            case PERFORM -> {
                perform.accept(trip);
                yield DriverActionResult.APPLIED;
            }
            case NOTHING_TO_DO -> DriverActionResult.APPLIED;
            case CONFLICT -> DriverActionResult.CONFLICT;
        };
    }

    private boolean wasAssigned(UUID companyId, UUID tripId, UUID driverUserId) {
        return assignments.assignedDriverIds(companyId, tripId).stream()
                .anyMatch(id -> fleet.findDriver(companyId, id)
                        .map(d -> d.userId().equals(driverUserId))
                        .orElse(false));
    }

    private void audit(
            UUID companyId,
            String action,
            TripStore.TripRow before,
            @Nullable String reasonCode,
            @Nullable String note) {
        var after = TripViews.detail(
                store, stopStore, store.findById(companyId, before.id()).orElseThrow());
        events.publishEvent(new AuditRecord(
                companyId,
                action,
                "Trip",
                before.id(),
                TripViews.detail(store, stopStore, before),
                after,
                reasonCode,
                note));
    }

    private Instant now() {
        return Instant.now(clock);
    }
}
