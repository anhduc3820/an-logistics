package vn.anlogistics.tms.fleet.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.fleet.application.ComplianceDocumentDto;
import vn.anlogistics.tms.fleet.application.CreateVehicleDocumentUseCase;
import vn.anlogistics.tms.fleet.application.CreateVehicleUseCase;
import vn.anlogistics.tms.fleet.application.GetVehicleUseCase;
import vn.anlogistics.tms.fleet.application.ListVehicleDocumentsUseCase;
import vn.anlogistics.tms.fleet.application.ListVehiclesUseCase;
import vn.anlogistics.tms.fleet.application.UpdateVehicleAvailabilityUseCase;
import vn.anlogistics.tms.fleet.application.UpdateVehicleDocumentUseCase;
import vn.anlogistics.tms.fleet.application.UpdateVehicleUseCase;
import vn.anlogistics.tms.fleet.application.VehicleDto;
import vn.anlogistics.tms.fleet.domain.VehicleAvailability;
import vn.anlogistics.tms.fleet.domain.VehicleOwnership;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** MDM-02 & DSP-03: hồ sơ xe, trạng thái sẵn sàng và giấy tờ xe (tab 4 § Danh mục và đội xe). */
@RestController
@RequestMapping("/api/v1/vehicles")
class VehicleController {

    private final ListVehiclesUseCase listVehicles;
    private final GetVehicleUseCase getVehicle;
    private final CreateVehicleUseCase createVehicle;
    private final UpdateVehicleUseCase updateVehicle;
    private final UpdateVehicleAvailabilityUseCase updateAvailability;
    private final ListVehicleDocumentsUseCase listDocuments;
    private final CreateVehicleDocumentUseCase createDocument;
    private final UpdateVehicleDocumentUseCase updateDocument;

    VehicleController(
            ListVehiclesUseCase listVehicles,
            GetVehicleUseCase getVehicle,
            CreateVehicleUseCase createVehicle,
            UpdateVehicleUseCase updateVehicle,
            UpdateVehicleAvailabilityUseCase updateAvailability,
            ListVehicleDocumentsUseCase listDocuments,
            CreateVehicleDocumentUseCase createDocument,
            UpdateVehicleDocumentUseCase updateDocument) {
        this.listVehicles = listVehicles;
        this.getVehicle = getVehicle;
        this.createVehicle = createVehicle;
        this.updateVehicle = updateVehicle;
        this.updateAvailability = updateAvailability;
        this.listDocuments = listDocuments;
        this.createDocument = createDocument;
        this.updateDocument = updateDocument;
    }

    @GetMapping
    @UseCaseEndpoint(ListVehiclesUseCase.class)
    ListVehiclesUseCase.VehiclePageView list(
            @RequestParam(required = false) @Nullable String q,
            @RequestParam(required = false) @Nullable String kind,
            @RequestParam(required = false) @Nullable String availability,
            @RequestParam(required = false) @Nullable UUID branchId,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return listVehicles.handle(q, kind, availability, branchId, includeArchived, page, size);
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetVehicleUseCase.class)
    VehicleDto get(@PathVariable UUID id) {
        return getVehicle.handle(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateVehicleUseCase.class)
    VehicleDto create(@Valid @RequestBody CreateVehicleRequest req) {
        return createVehicle.handle(new CreateVehicleUseCase.Command(
                req.branchId(),
                req.plate(),
                req.vehicleTypeId(),
                req.ownership() == null ? VehicleOwnership.OWNED : req.ownership(),
                req.payloadKg(),
                req.grossWeightKg(),
                req.defaultDriverId()));
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateVehicleUseCase.class)
    VehicleDto update(@PathVariable UUID id, @Valid @RequestBody UpdateVehicleRequest req) {
        return updateVehicle.handle(
                id,
                new UpdateVehicleUseCase.Command(
                        req.branchId(),
                        req.plate(),
                        req.vehicleTypeId(),
                        req.ownership() == null ? VehicleOwnership.OWNED : req.ownership(),
                        req.payloadKg(),
                        req.grossWeightKg(),
                        req.defaultDriverId(),
                        req.archived(),
                        req.version()));
    }

    @PostMapping("/{id}/availability")
    @UseCaseEndpoint(UpdateVehicleAvailabilityUseCase.class)
    VehicleDto updateAvailability(@PathVariable UUID id, @Valid @RequestBody UpdateVehicleAvailabilityRequest req) {
        return updateAvailability.handle(
                id, new UpdateVehicleAvailabilityUseCase.Command(req.availability(), req.note(), req.version()));
    }

    @GetMapping("/{id}/documents")
    @UseCaseEndpoint(ListVehicleDocumentsUseCase.class)
    List<ComplianceDocumentDto> listDocuments(
            @PathVariable UUID id, @RequestParam(defaultValue = "false") boolean includeArchived) {
        return listDocuments.handle(id, includeArchived);
    }

    @PostMapping("/{id}/documents")
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateVehicleDocumentUseCase.class)
    ComplianceDocumentDto createDocument(@PathVariable UUID id, @Valid @RequestBody CreateVehicleDocumentRequest req) {
        return createDocument.handle(
                id,
                new CreateVehicleDocumentUseCase.Command(
                        req.docType(),
                        req.docNo(),
                        req.issuedOn(),
                        req.expiresOn(),
                        req.photoKeys() == null ? List.of() : req.photoKeys()));
    }

    @PutMapping("/{id}/documents/{docId}")
    @UseCaseEndpoint(UpdateVehicleDocumentUseCase.class)
    ComplianceDocumentDto updateDocument(
            @PathVariable UUID id, @PathVariable UUID docId, @Valid @RequestBody UpdateVehicleDocumentRequest req) {
        return updateDocument.handle(
                id,
                docId,
                new UpdateVehicleDocumentUseCase.Command(
                        req.docNo(),
                        req.issuedOn(),
                        req.expiresOn(),
                        req.photoKeys() == null ? List.of() : req.photoKeys(),
                        req.archived(),
                        req.version()));
    }

    record CreateVehicleRequest(
            @Nullable UUID branchId,
            @NotBlank String plate,
            @NotNull UUID vehicleTypeId,
            @Nullable VehicleOwnership ownership,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable UUID defaultDriverId) {}

    record UpdateVehicleRequest(
            @Nullable UUID branchId,
            @NotBlank String plate,
            @NotNull UUID vehicleTypeId,
            @Nullable VehicleOwnership ownership,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable UUID defaultDriverId,
            boolean archived,
            @NotNull Long version) {}

    record UpdateVehicleAvailabilityRequest(
            @NotNull VehicleAvailability availability,
            @Nullable String note,
            @NotNull Long version) {}

    record CreateVehicleDocumentRequest(
            @NotBlank String docType,
            @Nullable String docNo,
            @Nullable LocalDate issuedOn,
            @Nullable LocalDate expiresOn,
            @Nullable List<String> photoKeys) {}

    record UpdateVehicleDocumentRequest(
            @Nullable String docNo,
            @Nullable LocalDate issuedOn,
            @Nullable LocalDate expiresOn,
            @Nullable List<String> photoKeys,
            boolean archived,
            @NotNull Long version) {}
}
