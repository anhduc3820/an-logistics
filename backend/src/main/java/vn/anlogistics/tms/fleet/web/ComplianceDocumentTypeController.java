package vn.anlogistics.tms.fleet.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
import vn.anlogistics.tms.fleet.application.ComplianceDocumentTypeDto;
import vn.anlogistics.tms.fleet.application.CreateComplianceDocumentTypeUseCase;
import vn.anlogistics.tms.fleet.application.ListComplianceDocumentTypesUseCase;
import vn.anlogistics.tms.fleet.application.UpdateComplianceDocumentTypeUseCase;
import vn.anlogistics.tms.fleet.domain.DocumentOwnerType;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

@RestController
@RequestMapping("/api/v1/compliance-document-types")
class ComplianceDocumentTypeController {

    private final ListComplianceDocumentTypesUseCase listUseCase;
    private final CreateComplianceDocumentTypeUseCase createUseCase;
    private final UpdateComplianceDocumentTypeUseCase updateUseCase;

    ComplianceDocumentTypeController(
            ListComplianceDocumentTypesUseCase listUseCase,
            CreateComplianceDocumentTypeUseCase createUseCase,
            UpdateComplianceDocumentTypeUseCase updateUseCase) {
        this.listUseCase = listUseCase;
        this.createUseCase = createUseCase;
        this.updateUseCase = updateUseCase;
    }

    @GetMapping
    @UseCaseEndpoint(ListComplianceDocumentTypesUseCase.class)
    List<ComplianceDocumentTypeDto> list(
            @RequestParam(required = false) @Nullable String ownerType,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return listUseCase.handle(ownerType, includeArchived);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateComplianceDocumentTypeUseCase.class)
    ComplianceDocumentTypeDto create(@Valid @RequestBody CreateComplianceDocumentTypeRequest req) {
        return createUseCase.handle(new CreateComplianceDocumentTypeUseCase.Command(
                req.code(),
                req.ownerType(),
                req.name(),
                req.hasExpiry(),
                req.blocksAssignment(),
                req.appliesToKinds() == null ? List.of() : req.appliesToKinds()));
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateComplianceDocumentTypeUseCase.class)
    ComplianceDocumentTypeDto update(
            @PathVariable UUID id, @Valid @RequestBody UpdateComplianceDocumentTypeRequest req) {
        return updateUseCase.handle(
                id,
                new UpdateComplianceDocumentTypeUseCase.Command(
                        req.name(),
                        req.hasExpiry(),
                        req.blocksAssignment(),
                        req.appliesToKinds() == null ? List.of() : req.appliesToKinds(),
                        req.archived(),
                        req.version()));
    }

    record CreateComplianceDocumentTypeRequest(
            @NotBlank String code,
            @NotNull DocumentOwnerType ownerType,
            @NotBlank String name,
            boolean hasExpiry,
            boolean blocksAssignment,
            @Nullable List<String> appliesToKinds) {}

    record UpdateComplianceDocumentTypeRequest(
            @NotBlank String name,
            boolean hasExpiry,
            boolean blocksAssignment,
            @Nullable List<String> appliesToKinds,
            boolean archived,
            @NotNull Long version) {}
}
