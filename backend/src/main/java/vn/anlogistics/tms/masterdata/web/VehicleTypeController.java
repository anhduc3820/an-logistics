package vn.anlogistics.tms.masterdata.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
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
import vn.anlogistics.tms.masterdata.application.CreateVehicleTypeUseCase;
import vn.anlogistics.tms.masterdata.application.GetVehicleTypeUseCase;
import vn.anlogistics.tms.masterdata.application.ListVehicleTypesUseCase;
import vn.anlogistics.tms.masterdata.application.UpdateVehicleTypeUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** MDM-01: danh mục loại xe (tab 4 § Danh mục và đội xe). */
@RestController
@RequestMapping("/api/v1/vehicle-types")
class VehicleTypeController {

    private final ListVehicleTypesUseCase listUseCase;
    private final GetVehicleTypeUseCase getUseCase;
    private final CreateVehicleTypeUseCase createUseCase;
    private final UpdateVehicleTypeUseCase updateUseCase;

    VehicleTypeController(
            ListVehicleTypesUseCase listUseCase,
            GetVehicleTypeUseCase getUseCase,
            CreateVehicleTypeUseCase createUseCase,
            UpdateVehicleTypeUseCase updateUseCase) {
        this.listUseCase = listUseCase;
        this.getUseCase = getUseCase;
        this.createUseCase = createUseCase;
        this.updateUseCase = updateUseCase;
    }

    record CreateVehicleTypeRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 20) String kind,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Short palletCapacity,
            @Nullable BigDecimal innerLengthM,
            @Nullable BigDecimal innerWidthM,
            @Nullable BigDecimal innerHeightM,
            @Nullable @Size(max = 30) String bodyType,
            @Nullable @Size(max = 20) List<String> equipment) {}

    record UpdateVehicleTypeRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 20) String kind,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Short palletCapacity,
            @Nullable BigDecimal innerLengthM,
            @Nullable BigDecimal innerWidthM,
            @Nullable BigDecimal innerHeightM,
            @Nullable @Size(max = 30) String bodyType,
            @Nullable @Size(max = 20) List<String> equipment,
            boolean archived,
            @NotNull Long version) {}

    @GetMapping
    @UseCaseEndpoint(ListVehicleTypesUseCase.class)
    List<ListVehicleTypesUseCase.VehicleTypeView> list(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return listUseCase.handle(includeArchived);
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetVehicleTypeUseCase.class)
    ListVehicleTypesUseCase.VehicleTypeView get(@PathVariable UUID id) {
        return getUseCase.handle(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateVehicleTypeUseCase.class)
    ListVehicleTypesUseCase.VehicleTypeView create(@Valid @RequestBody CreateVehicleTypeRequest body) {
        return createUseCase.handle(new CreateVehicleTypeUseCase.Command(
                body.code(),
                body.name(),
                body.kind(),
                body.payloadKg(),
                body.grossWeightKg(),
                body.volumeM3(),
                body.palletCapacity(),
                body.innerLengthM(),
                body.innerWidthM(),
                body.innerHeightM(),
                body.bodyType(),
                body.equipment() == null ? List.of() : body.equipment()));
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateVehicleTypeUseCase.class)
    ListVehicleTypesUseCase.VehicleTypeView update(
            @PathVariable UUID id, @Valid @RequestBody UpdateVehicleTypeRequest body) {
        return updateUseCase.handle(new UpdateVehicleTypeUseCase.Command(
                id,
                body.code(),
                body.name(),
                body.kind(),
                body.payloadKg(),
                body.grossWeightKg(),
                body.volumeM3(),
                body.palletCapacity(),
                body.innerLengthM(),
                body.innerWidthM(),
                body.innerHeightM(),
                body.bodyType(),
                body.equipment() == null ? List.of() : body.equipment(),
                body.archived(),
                body.version()));
    }
}
