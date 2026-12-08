package vn.anlogistics.tms.dispatch.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.dispatch.application.AssignTripUseCase;
import vn.anlogistics.tms.dispatch.application.CreateTripUseCase;
import vn.anlogistics.tms.dispatch.application.DispatchTripUseCase;
import vn.anlogistics.tms.dispatch.application.GetTripUseCase;
import vn.anlogistics.tms.dispatch.application.ListEligibleDriversUseCase;
import vn.anlogistics.tms.dispatch.application.ListEligibleVehiclesUseCase;
import vn.anlogistics.tms.dispatch.application.RecallTripUseCase;
import vn.anlogistics.tms.dispatch.application.TripViews;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Chuyến (DSP-01 lõi; tab 4 § Đơn hàng và điều phối). */
@RestController
@RequestMapping("/api/v1/trips")
class TripController {

    record CreateTripRequest(
            @NotEmpty @Size(max = 50) List<@NotNull UUID> orderIds,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt) {}

    record AssignTripRequest(
            @NotNull UUID vehicleId,
            @Nullable UUID trailerId,
            @NotNull UUID driverId,
            @Nullable List<@NotNull String> acknowledgedWarnings,
            @NotNull Long version) {}

    record TripVersionRequest(@NotNull Long version) {}

    private final CreateTripUseCase createTrip;
    private final GetTripUseCase getTrip;
    private final AssignTripUseCase assignTrip;
    private final DispatchTripUseCase dispatchTrip;
    private final RecallTripUseCase recallTrip;
    private final ListEligibleVehiclesUseCase listEligibleVehicles;
    private final ListEligibleDriversUseCase listEligibleDrivers;

    TripController(
            CreateTripUseCase createTrip,
            GetTripUseCase getTrip,
            AssignTripUseCase assignTrip,
            DispatchTripUseCase dispatchTrip,
            RecallTripUseCase recallTrip,
            ListEligibleVehiclesUseCase listEligibleVehicles,
            ListEligibleDriversUseCase listEligibleDrivers) {
        this.listEligibleVehicles = listEligibleVehicles;
        this.listEligibleDrivers = listEligibleDrivers;
        this.createTrip = createTrip;
        this.getTrip = getTrip;
        this.assignTrip = assignTrip;
        this.dispatchTrip = dispatchTrip;
        this.recallTrip = recallTrip;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateTripUseCase.class)
    TripViews.TripDetailView create(@Valid @RequestBody CreateTripRequest body) {
        return createTrip.handle(
                new CreateTripUseCase.Command(body.orderIds(), body.plannedStartAt(), body.plannedEndAt()));
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetTripUseCase.class)
    TripViews.TripDetailView get(@PathVariable UUID id) {
        return getTrip.handle(id);
    }

    @GetMapping("/{id}/eligible-vehicles")
    @UseCaseEndpoint(ListEligibleVehiclesUseCase.class)
    List<ListEligibleVehiclesUseCase.EligibleVehicleView> eligibleVehicles(
            @PathVariable UUID id, @RequestParam(required = false) @Nullable UUID trailerId) {
        return listEligibleVehicles.handle(id, trailerId);
    }

    @GetMapping("/{id}/eligible-drivers")
    @UseCaseEndpoint(ListEligibleDriversUseCase.class)
    List<ListEligibleDriversUseCase.EligibleDriverView> eligibleDrivers(
            @PathVariable UUID id,
            @RequestParam(required = false) @Nullable UUID vehicleId,
            @RequestParam(required = false) @Nullable UUID trailerId) {
        return listEligibleDrivers.handle(id, vehicleId, trailerId);
    }

    @PostMapping("/{id}/assign")
    @UseCaseEndpoint(AssignTripUseCase.class)
    TripViews.TripDetailView assign(@PathVariable UUID id, @Valid @RequestBody AssignTripRequest body) {
        var acknowledged = body.acknowledgedWarnings();
        return assignTrip.handle(new AssignTripUseCase.Command(
                id,
                body.vehicleId(),
                body.trailerId(),
                body.driverId(),
                acknowledged == null ? List.of() : acknowledged,
                body.version()));
    }

    @PostMapping("/{id}/dispatch")
    @UseCaseEndpoint(DispatchTripUseCase.class)
    TripViews.TripDetailView dispatch(@PathVariable UUID id, @Valid @RequestBody TripVersionRequest body) {
        return dispatchTrip.handle(new DispatchTripUseCase.Command(id, body.version()));
    }

    @PostMapping("/{id}/recall")
    @UseCaseEndpoint(RecallTripUseCase.class)
    TripViews.TripDetailView recall(@PathVariable UUID id, @Valid @RequestBody TripVersionRequest body) {
        return recallTrip.handle(new RecallTripUseCase.Command(id, body.version()));
    }
}
