package vn.anlogistics.tms.masterdata.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import vn.anlogistics.tms.masterdata.application.AddCarrierDriverUseCase;
import vn.anlogistics.tms.masterdata.application.AddCarrierVehicleUseCase;
import vn.anlogistics.tms.masterdata.application.CreateCarrierUseCase;
import vn.anlogistics.tms.masterdata.application.GetCarrierUseCase;
import vn.anlogistics.tms.masterdata.application.ListCarriersUseCase;
import vn.anlogistics.tms.masterdata.application.UpdateCarrierUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** MDM-07: nhà xe thuê ngoài, xe và tài xế thường dùng (tab 4 § Danh mục và đội xe). */
@RestController
@RequestMapping("/api/v1/carriers")
class CarrierController {

    private final ListCarriersUseCase listCarriers;
    private final GetCarrierUseCase getCarrier;
    private final CreateCarrierUseCase createCarrier;
    private final UpdateCarrierUseCase updateCarrier;
    private final AddCarrierVehicleUseCase addVehicle;
    private final AddCarrierDriverUseCase addDriver;

    CarrierController(
            ListCarriersUseCase listCarriers,
            GetCarrierUseCase getCarrier,
            CreateCarrierUseCase createCarrier,
            UpdateCarrierUseCase updateCarrier,
            AddCarrierVehicleUseCase addVehicle,
            AddCarrierDriverUseCase addDriver) {
        this.listCarriers = listCarriers;
        this.getCarrier = getCarrier;
        this.createCarrier = createCarrier;
        this.updateCarrier = updateCarrier;
        this.addVehicle = addVehicle;
        this.addDriver = addDriver;
    }

    record CreateCarrierRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 200) String name,
            @Nullable @Size(max = 40) String taxCode,
            @Nullable @Size(max = 120) String contactName,
            @Nullable @Size(max = 30) String contactPhone) {}

    record UpdateCarrierRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 200) String name,
            @Nullable @Size(max = 40) String taxCode,
            @Nullable @Size(max = 120) String contactName,
            @Nullable @Size(max = 30) String contactPhone,
            boolean archived,
            @NotNull Long version) {}

    record AddVehicleRequest(
            @NotBlank @Size(max = 30) String plate,
            @Nullable UUID vehicleTypeId) {}

    record AddDriverRequest(
            @NotBlank @Size(max = 120) String fullName,
            @Nullable @Size(max = 30) String phone) {}

    @GetMapping
    @UseCaseEndpoint(ListCarriersUseCase.class)
    List<ListCarriersUseCase.CarrierView> list(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return listCarriers.handle(includeArchived);
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetCarrierUseCase.class)
    ListCarriersUseCase.CarrierView get(@PathVariable UUID id) {
        return getCarrier.handle(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateCarrierUseCase.class)
    ListCarriersUseCase.CarrierView create(@Valid @RequestBody CreateCarrierRequest body) {
        return createCarrier.handle(new CreateCarrierUseCase.Command(
                body.code(), body.name(), body.taxCode(), body.contactName(), body.contactPhone()));
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateCarrierUseCase.class)
    ListCarriersUseCase.CarrierView update(@PathVariable UUID id, @Valid @RequestBody UpdateCarrierRequest body) {
        return updateCarrier.handle(new UpdateCarrierUseCase.Command(
                id,
                body.code(),
                body.name(),
                body.taxCode(),
                body.contactName(),
                body.contactPhone(),
                body.archived(),
                body.version()));
    }

    @PostMapping("/{id}/vehicles")
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(AddCarrierVehicleUseCase.class)
    ListCarriersUseCase.CarrierVehicleView addVehicle(
            @PathVariable UUID id, @Valid @RequestBody AddVehicleRequest body) {
        return addVehicle.handle(new AddCarrierVehicleUseCase.Command(id, body.plate(), body.vehicleTypeId()));
    }

    @PostMapping("/{id}/drivers")
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(AddCarrierDriverUseCase.class)
    ListCarriersUseCase.CarrierDriverView addDriver(@PathVariable UUID id, @Valid @RequestBody AddDriverRequest body) {
        return addDriver.handle(new AddCarrierDriverUseCase.Command(id, body.fullName(), body.phone()));
    }
}
