package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.domain.DriverTripCursor;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;

/** Cài đặt {@link DispatchApi}. Chạy trong giao dịch của người gọi. */
@Component
class DispatchFacade implements DispatchApi {

    private final TripStore store;
    private final DriverTripAssembler assembler;
    private final Clock clock;

    private final DriverTripActions actions;

    DispatchFacade(TripStore store, DriverTripAssembler assembler, DriverTripActions actions, Clock clock) {
        this.actions = actions;
        this.store = store;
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
    public boolean hasTripInProgress(UUID companyId, UUID driverUserId) {
        return store.hasTripInProgress(companyId, driverUserId);
    }
}
