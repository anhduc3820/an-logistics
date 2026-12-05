package vn.anlogistics.tms.fleet.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
import vn.anlogistics.tms.fleet.application.CreateDriverDocumentUseCase;
import vn.anlogistics.tms.fleet.application.CreateDriverLeaveUseCase;
import vn.anlogistics.tms.fleet.application.CreateDriverUseCase;
import vn.anlogistics.tms.fleet.application.DriverDto;
import vn.anlogistics.tms.fleet.application.DriverLeaveDto;
import vn.anlogistics.tms.fleet.application.GetDriverUseCase;
import vn.anlogistics.tms.fleet.application.ListDriverDocumentsUseCase;
import vn.anlogistics.tms.fleet.application.ListDriverLeavesUseCase;
import vn.anlogistics.tms.fleet.application.ListDriversUseCase;
import vn.anlogistics.tms.fleet.application.UpdateDriverDocumentUseCase;
import vn.anlogistics.tms.fleet.application.UpdateDriverLeaveUseCase;
import vn.anlogistics.tms.fleet.application.UpdateDriverUseCase;
import vn.anlogistics.tms.fleet.domain.DriverStatus;
import vn.anlogistics.tms.fleet.domain.LicenseScheme;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** MDM-03: hồ sơ tài xế, GPLX và ngày nghỉ (tab 4 § Danh mục và đội xe). */
@RestController
@RequestMapping("/api/v1/drivers")
class DriverController {

    private final ListDriversUseCase listDrivers;
    private final GetDriverUseCase getDriver;
    private final CreateDriverUseCase createDriver;
    private final UpdateDriverUseCase updateDriver;
    private final ListDriverDocumentsUseCase listDocuments;
    private final CreateDriverDocumentUseCase createDocument;
    private final UpdateDriverDocumentUseCase updateDocument;
    private final ListDriverLeavesUseCase listLeaves;
    private final CreateDriverLeaveUseCase createLeave;
    private final UpdateDriverLeaveUseCase updateLeave;

    DriverController(
            ListDriversUseCase listDrivers,
            GetDriverUseCase getDriver,
            CreateDriverUseCase createDriver,
            UpdateDriverUseCase updateDriver,
            ListDriverDocumentsUseCase listDocuments,
            CreateDriverDocumentUseCase createDocument,
            UpdateDriverDocumentUseCase updateDocument,
            ListDriverLeavesUseCase listLeaves,
            CreateDriverLeaveUseCase createLeave,
            UpdateDriverLeaveUseCase updateLeave) {
        this.listDrivers = listDrivers;
        this.getDriver = getDriver;
        this.createDriver = createDriver;
        this.updateDriver = updateDriver;
        this.listDocuments = listDocuments;
        this.createDocument = createDocument;
        this.updateDocument = updateDocument;
        this.listLeaves = listLeaves;
        this.createLeave = createLeave;
        this.updateLeave = updateLeave;
    }

    @GetMapping
    @UseCaseEndpoint(ListDriversUseCase.class)
    ListDriversUseCase.DriverPageView list(
            @RequestParam(required = false) @Nullable String status,
            @RequestParam(required = false) @Nullable UUID branchId,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return listDrivers.handle(status, branchId, includeArchived, page, size);
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetDriverUseCase.class)
    DriverDto get(@PathVariable UUID id) {
        return getDriver.handle(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateDriverUseCase.class)
    DriverDto create(@Valid @RequestBody CreateDriverRequest req) {
        return createDriver.handle(new CreateDriverUseCase.Command(
                req.branchId(), req.userId(), req.employeeCode(), req.defaultVehicleId()));
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateDriverUseCase.class)
    DriverDto update(@PathVariable UUID id, @Valid @RequestBody UpdateDriverRequest req) {
        return updateDriver.handle(
                id,
                new UpdateDriverUseCase.Command(
                        req.branchId(),
                        req.employeeCode(),
                        req.status() == null ? DriverStatus.ACTIVE : req.status(),
                        req.statusNote(),
                        req.defaultVehicleId(),
                        req.archived(),
                        req.version()));
    }

    @GetMapping("/{id}/documents")
    @UseCaseEndpoint(ListDriverDocumentsUseCase.class)
    List<ComplianceDocumentDto> listDocuments(
            @PathVariable UUID id, @RequestParam(defaultValue = "false") boolean includeArchived) {
        return listDocuments.handle(id, includeArchived);
    }

    @PostMapping("/{id}/documents")
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateDriverDocumentUseCase.class)
    ComplianceDocumentDto createDocument(@PathVariable UUID id, @Valid @RequestBody CreateDriverDocumentRequest req) {
        return createDocument.handle(
                id,
                new CreateDriverDocumentUseCase.Command(
                        req.docType(),
                        req.docNo(),
                        req.issuedOn(),
                        req.expiresOn(),
                        req.licenseClasses() == null ? List.of() : req.licenseClasses(),
                        req.licenseScheme(),
                        req.photoKeys() == null ? List.of() : req.photoKeys()));
    }

    @PutMapping("/{id}/documents/{docId}")
    @UseCaseEndpoint(UpdateDriverDocumentUseCase.class)
    ComplianceDocumentDto updateDocument(
            @PathVariable UUID id, @PathVariable UUID docId, @Valid @RequestBody UpdateDriverDocumentRequest req) {
        return updateDocument.handle(
                id,
                docId,
                new UpdateDriverDocumentUseCase.Command(
                        req.docNo(),
                        req.issuedOn(),
                        req.expiresOn(),
                        req.licenseClasses() == null ? List.of() : req.licenseClasses(),
                        req.licenseScheme(),
                        req.photoKeys() == null ? List.of() : req.photoKeys(),
                        req.archived(),
                        req.version()));
    }

    @GetMapping("/{id}/leaves")
    @UseCaseEndpoint(ListDriverLeavesUseCase.class)
    List<DriverLeaveDto> listLeaves(@PathVariable UUID id) {
        return listLeaves.handle(id);
    }

    @PostMapping("/{id}/leaves")
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateDriverLeaveUseCase.class)
    DriverLeaveDto createLeave(@PathVariable UUID id, @Valid @RequestBody CreateDriverLeaveRequest req) {
        return createLeave.handle(id, new CreateDriverLeaveUseCase.Command(req.fromDate(), req.toDate(), req.note()));
    }

    @PutMapping("/{id}/leaves/{leaveId}")
    @UseCaseEndpoint(UpdateDriverLeaveUseCase.class)
    DriverLeaveDto updateLeave(
            @PathVariable UUID id, @PathVariable UUID leaveId, @Valid @RequestBody UpdateDriverLeaveRequest req) {
        return updateLeave.handle(
                id,
                leaveId,
                new UpdateDriverLeaveUseCase.Command(req.fromDate(), req.toDate(), req.note(), req.version()));
    }

    record CreateDriverRequest(
            @Nullable UUID branchId,
            @NotNull UUID userId,
            @Nullable String employeeCode,
            @Nullable UUID defaultVehicleId) {}

    record UpdateDriverRequest(
            @Nullable UUID branchId,
            @Nullable String employeeCode,
            @Nullable DriverStatus status,
            @Nullable String statusNote,
            @Nullable UUID defaultVehicleId,
            boolean archived,
            @NotNull Long version) {}

    record CreateDriverDocumentRequest(
            @NotBlank String docType,
            @Nullable String docNo,
            @Nullable LocalDate issuedOn,
            @Nullable LocalDate expiresOn,
            @Nullable List<String> licenseClasses,
            @Nullable LicenseScheme licenseScheme,
            @Nullable List<String> photoKeys) {}

    record UpdateDriverDocumentRequest(
            @Nullable String docNo,
            @Nullable LocalDate issuedOn,
            @Nullable LocalDate expiresOn,
            @Nullable List<String> licenseClasses,
            @Nullable LicenseScheme licenseScheme,
            @Nullable List<String> photoKeys,
            boolean archived,
            @NotNull Long version) {}

    record CreateDriverLeaveRequest(
            @NotNull LocalDate fromDate,
            @NotNull LocalDate toDate,
            @Nullable String note) {}

    record UpdateDriverLeaveRequest(
            @NotNull LocalDate fromDate,
            @NotNull LocalDate toDate,
            @Nullable String note,
            @NotNull Long version) {}
}
