package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.Trip;
import vn.anlogistics.tms.dispatch.domain.TripTransition;
import vn.anlogistics.tms.dispatch.infrastructure.TripAssignmentStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStopStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.TripRecalled;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Thu hồi chuyến đã gửi, chưa được nhận, về {@code DRAFT} ({@code POST /trips/{id}/recall}). Giữ xe và tài xế. */
@Component
public class RecallTripUseCase {

    public record Command(UUID tripId, long version) {}

    private final CompanyContext context;
    private final TripStore store;
    private final TripStopStore stopStore;
    private final TripAssignmentStore assignments;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    RecallTripUseCase(
            CompanyContext context,
            TripStore store,
            TripStopStore stopStore,
            TripAssignmentStore assignments,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.stopStore = stopStore;
        this.assignments = assignments;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.TRIP_DISPATCH)
    @Transactional
    public TripViews.TripDetailView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var trip = TripSupport.lock(store, companyId, cmd.tripId(), cmd.version());
        Trip.apply(trip.status(), trip.kind(), new TripTransition.Recall());

        Instant now = Instant.now(clock);
        var before = TripViews.detail(store, stopStore, trip);
        store.markRecalled(companyId, trip.id(), now, actorId);
        assignments.insertAssignment(companyId, trip.id(), "RECALLED", trip, null, null, now, actorId);
        var view = TripViews.detail(
                store, stopStore, store.findById(companyId, trip.id()).orElseThrow());
        events.publishEvent(new TripRecalled(
                ids.newId(), now, companyId, trip.id(), trip.code(), Objects.requireNonNull(trip.driverUserId())));
        events.publishEvent(new AuditRecord(companyId, "TRIP_RECALLED", "Trip", trip.id(), before, view, null, null));
        return view;
    }
}
