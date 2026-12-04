package vn.anlogistics.tms.masterdata.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import vn.anlogistics.tms.masterdata.application.CreateContractUseCase;
import vn.anlogistics.tms.masterdata.application.GetContractUseCase;
import vn.anlogistics.tms.masterdata.application.ListContractsUseCase;
import vn.anlogistics.tms.masterdata.application.UpdateContractUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** MDM-05: hợp đồng và quy tắc xếp kỳ bảng kê (tab 4 § Danh mục và đội xe). */
@RestController
@RequestMapping("/api/v1/contracts")
class ContractController {

    private final ListContractsUseCase listUseCase;
    private final GetContractUseCase getUseCase;
    private final CreateContractUseCase createUseCase;
    private final UpdateContractUseCase updateUseCase;

    ContractController(
            ListContractsUseCase listUseCase,
            GetContractUseCase getUseCase,
            CreateContractUseCase createUseCase,
            UpdateContractUseCase updateUseCase) {
        this.listUseCase = listUseCase;
        this.getUseCase = getUseCase;
        this.createUseCase = createUseCase;
        this.updateUseCase = updateUseCase;
    }

    record CreateContractRequest(
            @NotNull UUID customerId,
            @NotBlank @Size(max = 60) String code,
            @NotNull LocalDate validFrom,
            @Nullable LocalDate validTo,
            @NotBlank @Size(max = 20) String periodType,
            short periodAnchorDay,
            @NotBlank @Size(max = 30) String assignmentRule,
            @Nullable @Size(max = 40) String statementTemplate,
            @Nullable @Size(max = 20) List<String> fileKeys,
            @Nullable @Size(max = 1000) String notes) {}

    record UpdateContractRequest(
            @NotBlank @Size(max = 60) String code,
            @NotNull LocalDate validFrom,
            @Nullable LocalDate validTo,
            @NotBlank @Size(max = 20) String periodType,
            short periodAnchorDay,
            @NotBlank @Size(max = 30) String assignmentRule,
            @Nullable @Size(max = 40) String statementTemplate,
            @Nullable @Size(max = 20) List<String> fileKeys,
            @Nullable @Size(max = 1000) String notes,
            boolean archived,
            @NotNull Long version) {}

    @GetMapping
    @UseCaseEndpoint(ListContractsUseCase.class)
    List<ListContractsUseCase.ContractView> list(
            @RequestParam(required = false) @Nullable UUID customerId,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return listUseCase.handle(customerId, includeArchived);
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetContractUseCase.class)
    ListContractsUseCase.ContractView get(@PathVariable UUID id) {
        return getUseCase.handle(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateContractUseCase.class)
    ListContractsUseCase.ContractView create(@Valid @RequestBody CreateContractRequest body) {
        return createUseCase.handle(new CreateContractUseCase.Command(
                body.customerId(),
                body.code(),
                body.validFrom(),
                body.validTo(),
                body.periodType(),
                body.periodAnchorDay(),
                body.assignmentRule(),
                body.statementTemplate(),
                body.fileKeys() == null ? List.of() : body.fileKeys(),
                body.notes()));
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateContractUseCase.class)
    ListContractsUseCase.ContractView update(@PathVariable UUID id, @Valid @RequestBody UpdateContractRequest body) {
        return updateUseCase.handle(new UpdateContractUseCase.Command(
                id,
                body.code(),
                body.validFrom(),
                body.validTo(),
                body.periodType(),
                body.periodAnchorDay(),
                body.assignmentRule(),
                body.statementTemplate(),
                body.fileKeys() == null ? List.of() : body.fileKeys(),
                body.notes(),
                body.archived(),
                body.version()));
    }
}
