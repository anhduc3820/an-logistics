package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.domain.DriverTripCursor;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;

/** Cài đặt {@link DispatchApi}. Chạy trong giao dịch của người gọi. */
@Component
class DispatchFacade implements DispatchApi {

    private final TripStore store;
    private final DriverTripAssembler assembler;
    private final Clock clock;

    DispatchFacade(TripStore store, DriverTripAssembler assembler, Clock clock) {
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
}
