package vn.anlogistics.tms.execution.web;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.application.GetDriverTripUseCase;
import vn.anlogistics.tms.execution.application.GetDriverTripsUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Chuyến của tài xế (DRV-02; tab 4 § Tài xế). */
@RestController
@RequestMapping("/api/v1/driver/trips")
class DriverTripsController {

    private final GetDriverTripsUseCase getTrips;
    private final GetDriverTripUseCase getTrip;

    DriverTripsController(GetDriverTripsUseCase getTrips, GetDriverTripUseCase getTrip) {
        this.getTrips = getTrips;
        this.getTrip = getTrip;
    }

    @GetMapping
    @UseCaseEndpoint(GetDriverTripsUseCase.class)
    DispatchApi.DriverTripsPage list(@RequestParam(required = false) @Nullable String since) {
        return getTrips.handle(since);
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetDriverTripUseCase.class)
    DispatchApi.DriverTrip get(@PathVariable UUID id) {
        return getTrip.handle(id);
    }
}
