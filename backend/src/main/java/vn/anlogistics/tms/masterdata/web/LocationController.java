package vn.anlogistics.tms.masterdata.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import vn.anlogistics.tms.masterdata.application.CreateLocationUseCase;
import vn.anlogistics.tms.masterdata.application.GetLocationUseCase;
import vn.anlogistics.tms.masterdata.application.ListLocationsUseCase;
import vn.anlogistics.tms.masterdata.application.UpdateLocationUseCase;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** MDM-06: địa điểm thường dùng (tab 4 § Danh mục và đội xe). */
@RestController
@RequestMapping("/api/v1/locations")
class LocationController {

    private final ListLocationsUseCase listUseCase;
    private final GetLocationUseCase getUseCase;
    private final CreateLocationUseCase createUseCase;
    private final UpdateLocationUseCase updateUseCase;

    LocationController(
            ListLocationsUseCase listUseCase,
            GetLocationUseCase getUseCase,
            CreateLocationUseCase createUseCase,
            UpdateLocationUseCase updateUseCase) {
        this.listUseCase = listUseCase;
        this.getUseCase = getUseCase;
        this.createUseCase = createUseCase;
        this.updateUseCase = updateUseCase;
    }

    record CreateLocationRequest(
            @Nullable UUID partyId,
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 400) String addressText,
            double lat,
            double lng,
            @Nullable Integer geofenceRadiusM,
            @Nullable @Size(max = 2000) String receivingHoursJson,
            @Nullable @Size(max = 120) String contactName,
            @Nullable @Size(max = 30) String contactPhone,
            @Nullable @Size(max = 500) String accessNote,
            @Nullable @Size(max = 40) String geocodeProvider) {}

    record UpdateLocationRequest(
            @Nullable UUID partyId,
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 400) String addressText,
            double lat,
            double lng,
            @Nullable Integer geofenceRadiusM,
            @Nullable @Size(max = 2000) String receivingHoursJson,
            @Nullable @Size(max = 120) String contactName,
            @Nullable @Size(max = 30) String contactPhone,
            @Nullable @Size(max = 500) String accessNote,
            @Nullable @Size(max = 40) String geocodeProvider,
            boolean archived,
            @NotNull Long version) {}

    @GetMapping
    @UseCaseEndpoint(ListLocationsUseCase.class)
    PageResult<ListLocationsUseCase.LocationView> list(
            @RequestParam(required = false) @Nullable UUID partyId,
            @RequestParam(required = false) @Nullable String search,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return listUseCase.handle(partyId, search, includeArchived, page, size);
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetLocationUseCase.class)
    ListLocationsUseCase.LocationView get(@PathVariable UUID id) {
        return getUseCase.handle(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateLocationUseCase.class)
    ListLocationsUseCase.LocationView create(@Valid @RequestBody CreateLocationRequest body) {
        return createUseCase.handle(new CreateLocationUseCase.Command(
                body.partyId(),
                body.name(),
                body.addressText(),
                body.lat(),
                body.lng(),
                body.geofenceRadiusM(),
                body.receivingHoursJson(),
                body.contactName(),
                body.contactPhone(),
                body.accessNote(),
                body.geocodeProvider()));
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateLocationUseCase.class)
    ListLocationsUseCase.LocationView update(@PathVariable UUID id, @Valid @RequestBody UpdateLocationRequest body) {
        return updateUseCase.handle(new UpdateLocationUseCase.Command(
                id,
                body.partyId(),
                body.name(),
                body.addressText(),
                body.lat(),
                body.lng(),
                body.geofenceRadiusM(),
                body.receivingHoursJson(),
                body.contactName(),
                body.contactPhone(),
                body.accessNote(),
                body.geocodeProvider(),
                body.archived(),
                body.version()));
    }
}
