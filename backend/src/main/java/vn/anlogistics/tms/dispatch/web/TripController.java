package vn.anlogistics.tms.dispatch.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.dispatch.application.AssignTripUseCase;
import vn.anlogistics.tms.dispatch.application.CancelTripUseCase;
import vn.anlogistics.tms.dispatch.application.CreateTripUseCase;
import vn.anlogistics.tms.dispatch.application.DispatchTripUseCase;
import vn.anlogistics.tms.dispatch.application.GetTripUseCase;
import vn.anlogistics.tms.dispatch.application.ListEligibleDriversUseCase;
import vn.anlogistics.tms.dispatch.application.ListEligibleVehiclesUseCase;
import vn.anlogistics.tms.dispatch.application.ListTripsUseCase;
import vn.anlogistics.tms.dispatch.application.PrintWaybillUseCase;
import vn.anlogistics.tms.dispatch.application.RecallTripUseCase;
import vn.anlogistics.tms.dispatch.application.TransferTripUseCase;
import vn.anlogistics.tms.dispatch.application.TripViews;
import vn.anlogistics.tms.dispatch.application.UpdateTripUseCase;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Chuyến (DSP-01 lõi; tab 4 § Đơn hàng và điều phối). */
@RestController
@RequestMapping("/api/v1/trips")
class TripController {

    record CreateTripRequest(
            @NotEmpty @Size(max = 50) List<@NotNull UUID> orderIds,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt,
            @Nullable TripKind kind,
            TripViews.@Nullable Outsource outsource) {}

    record AssignTripRequest(
            @NotNull UUID vehicleId,
            @Nullable UUID trailerId,
            @NotNull UUID driverId,
            @Nullable List<@NotNull String> acknowledgedWarnings,
            @NotNull Long version) {}

    record TransferTripRequest(
            @Nullable String reasonCode,
            @Nullable @Size(max = 500) String reasonNote,
            @NotNull Long version) {}

    record TripVersionRequest(@NotNull Long version) {}

    record DispatchTripRequest(
            @Nullable List<@NotNull String> acknowledgedWarnings,
            @NotNull Long version) {}

    record UpdateTripRequest(
            @NotEmpty @Size(max = 50) List<@NotNull UUID> orderIds,
            @Nullable @Size(max = 100) List<@NotNull UUID> stopSequence,
            @Nullable Instant plannedStartAt,
            @Nullable Instant plannedEndAt,
            @Nullable List<@NotNull String> acknowledgedWarnings,
            TripViews.@Nullable Outsource outsource,
            @NotNull Long version) {}

    record CancelTripRequest(
            @Nullable String reasonCode,
            @Nullable @Size(max = 500) String reasonNote,
            @Nullable List<@NotNull String> acknowledgedWarnings,
            @NotNull Long version) {}

    private final CreateTripUseCase createTrip;
    private final GetTripUseCase getTrip;
    private final AssignTripUseCase assignTrip;
    private final DispatchTripUseCase dispatchTrip;
    private final RecallTripUseCase recallTrip;
    private final ListEligibleVehiclesUseCase listEligibleVehicles;
    private final ListEligibleDriversUseCase listEligibleDrivers;
    private final ListTripsUseCase listTrips;
    private final UpdateTripUseCase updateTrip;
    private final CancelTripUseCase cancelTrip;
    private final TransferTripUseCase transferTrip;
    private final PrintWaybillUseCase printWaybill;

    TripController(
            CreateTripUseCase createTrip,
            GetTripUseCase getTrip,
            AssignTripUseCase assignTrip,
            DispatchTripUseCase dispatchTrip,
            RecallTripUseCase recallTrip,
            ListEligibleVehiclesUseCase listEligibleVehicles,
            ListEligibleDriversUseCase listEligibleDrivers,
            ListTripsUseCase listTrips,
            UpdateTripUseCase updateTrip,
            CancelTripUseCase cancelTrip,
            TransferTripUseCase transferTrip,
            PrintWaybillUseCase printWaybill) {
        this.printWaybill = printWaybill;
        this.transferTrip = transferTrip;
        this.listTrips = listTrips;
        this.updateTrip = updateTrip;
        this.cancelTrip = cancelTrip;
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
        var kind = body.kind();
        return createTrip.handle(new CreateTripUseCase.Command(
                body.orderIds(),
                body.plannedStartAt(),
                body.plannedEndAt(),
                kind == null ? TripKind.OWN : kind,
                body.outsource()));
    }

    @GetMapping
    @UseCaseEndpoint(ListTripsUseCase.class)
    PageResult<TripViews.TripSummaryView> list(
            @RequestParam(required = false) @Nullable LocalDate date,
            @RequestParam(required = false) @Nullable TripStatus status,
            @RequestParam(required = false) @Size(max = 50) @Nullable String code,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return listTrips.handle(date, status, code, page, size);
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateTripUseCase.class)
    TripViews.TripDetailView update(@PathVariable UUID id, @Valid @RequestBody UpdateTripRequest body) {
        var acknowledged = body.acknowledgedWarnings();
        return updateTrip.handle(new UpdateTripUseCase.Command(
                id,
                body.orderIds(),
                body.stopSequence(),
                body.plannedStartAt(),
                body.plannedEndAt(),
                acknowledged == null ? List.of() : acknowledged,
                body.outsource(),
                body.version()));
    }

    @PostMapping("/{id}/cancel")
    @UseCaseEndpoint(CancelTripUseCase.class)
    TripViews.TripDetailView cancel(@PathVariable UUID id, @Valid @RequestBody CancelTripRequest body) {
        var acknowledged = body.acknowledgedWarnings();
        return cancelTrip.handle(new CancelTripUseCase.Command(
                id,
                body.reasonCode(),
                body.reasonNote(),
                acknowledged == null ? List.of() : acknowledged,
                body.version()));
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetTripUseCase.class)
    TripViews.TripDetailView get(@PathVariable UUID id) {
        return getTrip.handle(id);
    }

    @GetMapping(value = "/{id}/waybill.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @UseCaseEndpoint(PrintWaybillUseCase.class)
    ResponseEntity<byte[]> waybill(@PathVariable UUID id) {
        var pdf = printWaybill.handle(id);
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(pdf.filename())
                                .build()
                                .toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf.content());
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

    @PostMapping("/{id}/transfer")
    @UseCaseEndpoint(TransferTripUseCase.class)
    TransferTripUseCase.TransferTripResult transfer(
            @PathVariable UUID id, @Valid @RequestBody TransferTripRequest body) {
        return transferTrip.handle(
                new TransferTripUseCase.Command(id, body.reasonCode(), body.reasonNote(), body.version()));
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
    TripViews.TripDetailView dispatch(@PathVariable UUID id, @Valid @RequestBody DispatchTripRequest body) {
        var acknowledged = body.acknowledgedWarnings();
        return dispatchTrip.handle(
                new DispatchTripUseCase.Command(id, acknowledged == null ? List.of() : acknowledged, body.version()));
    }

    @PostMapping("/{id}/recall")
    @UseCaseEndpoint(RecallTripUseCase.class)
    TripViews.TripDetailView recall(@PathVariable UUID id, @Valid @RequestBody TripVersionRequest body) {
        return recallTrip.handle(new RecallTripUseCase.Command(id, body.version()));
    }
}
