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
import vn.anlogistics.tms.masterdata.application.CreateCustomerPartyUseCase;
import vn.anlogistics.tms.masterdata.application.CreateCustomerUseCase;
import vn.anlogistics.tms.masterdata.application.GetCustomerNotificationSettingsUseCase;
import vn.anlogistics.tms.masterdata.application.GetCustomerUseCase;
import vn.anlogistics.tms.masterdata.application.ListCustomerPartiesUseCase;
import vn.anlogistics.tms.masterdata.application.ListCustomersUseCase;
import vn.anlogistics.tms.masterdata.application.UpdateCustomerNotificationSettingsUseCase;
import vn.anlogistics.tms.masterdata.application.UpdateCustomerPartyUseCase;
import vn.anlogistics.tms.masterdata.application.UpdateCustomerUseCase;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** MDM-04: khách hàng và bên gửi/nhận (tab 4 § Danh mục và đội xe). */
@RestController
@RequestMapping("/api/v1/customers")
class CustomerController {

    private final ListCustomersUseCase listCustomers;
    private final GetCustomerUseCase getCustomer;
    private final CreateCustomerUseCase createCustomer;
    private final UpdateCustomerUseCase updateCustomer;
    private final GetCustomerNotificationSettingsUseCase getNotificationSettings;
    private final UpdateCustomerNotificationSettingsUseCase updateNotificationSettings;
    private final ListCustomerPartiesUseCase listParties;
    private final CreateCustomerPartyUseCase createParty;
    private final UpdateCustomerPartyUseCase updateParty;

    CustomerController(
            ListCustomersUseCase listCustomers,
            GetCustomerUseCase getCustomer,
            CreateCustomerUseCase createCustomer,
            UpdateCustomerUseCase updateCustomer,
            GetCustomerNotificationSettingsUseCase getNotificationSettings,
            UpdateCustomerNotificationSettingsUseCase updateNotificationSettings,
            ListCustomerPartiesUseCase listParties,
            CreateCustomerPartyUseCase createParty,
            UpdateCustomerPartyUseCase updateParty) {
        this.listCustomers = listCustomers;
        this.getCustomer = getCustomer;
        this.createCustomer = createCustomer;
        this.updateCustomer = updateCustomer;
        this.getNotificationSettings = getNotificationSettings;
        this.updateNotificationSettings = updateNotificationSettings;
        this.listParties = listParties;
        this.createParty = createParty;
        this.updateParty = updateParty;
    }

    record CreateCustomerRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 200) String name,
            @Nullable @Size(max = 40) String taxCode,
            @Nullable @Size(max = 120) String contactName,
            @Nullable @Size(max = 30) String contactPhone,
            @Nullable @Size(max = 120) String contactEmail,
            @Nullable @Size(max = 300) String billingAddressText,
            @Nullable Short pickupMinPhotos,
            @Nullable Short deliveryMinPhotos,
            @Nullable Boolean signatureRequired,
            @Nullable Boolean documentPhotoRequired,
            @Nullable Boolean recipientNameRequired,
            @Nullable Boolean paperworkRequired,
            @Nullable Boolean paperworkReturnRequired,
            @Nullable Boolean palletReturnRequired,
            @Nullable Boolean noShare,
            @Nullable Short photoRetentionMonths) {}

    record UpdateCustomerRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 200) String name,
            @Nullable @Size(max = 40) String taxCode,
            @Nullable @Size(max = 120) String contactName,
            @Nullable @Size(max = 30) String contactPhone,
            @Nullable @Size(max = 120) String contactEmail,
            @Nullable @Size(max = 300) String billingAddressText,
            short pickupMinPhotos,
            short deliveryMinPhotos,
            boolean signatureRequired,
            boolean documentPhotoRequired,
            boolean recipientNameRequired,
            boolean paperworkRequired,
            boolean paperworkReturnRequired,
            @Nullable Boolean palletReturnRequired,
            boolean noShare,
            @Nullable Short photoRetentionMonths,
            boolean archived,
            @NotNull Long version) {}

    record NotificationSettingsRequest(
            boolean emailEnabled,
            @NotNull @Size(max = 20) List<@NotBlank @Size(max = 120) String> emails,
            @NotNull @Size(max = 10) List<@NotBlank String> events,
            @NotNull Long version) {}

    record CreatePartyRequest(
            @Nullable @Size(max = 40) String code,
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 30) String kind,
            @Nullable @Size(max = 120) String contactName,
            @Nullable @Size(max = 30) String contactPhone) {}

    record UpdatePartyRequest(
            @Nullable @Size(max = 40) String code,
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 30) String kind,
            @Nullable @Size(max = 120) String contactName,
            @Nullable @Size(max = 30) String contactPhone,
            boolean archived,
            @NotNull Long version) {}

    @GetMapping
    @UseCaseEndpoint(ListCustomersUseCase.class)
    PageResult<ListCustomersUseCase.CustomerView> list(
            @RequestParam(required = false) @Nullable String search,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return listCustomers.handle(search, includeArchived, page, size);
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetCustomerUseCase.class)
    ListCustomersUseCase.CustomerView get(@PathVariable UUID id) {
        return getCustomer.handle(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateCustomerUseCase.class)
    ListCustomersUseCase.CustomerView create(@Valid @RequestBody CreateCustomerRequest body) {
        return createCustomer.handle(new CreateCustomerUseCase.Command(
                body.code(),
                body.name(),
                body.taxCode(),
                body.contactName(),
                body.contactPhone(),
                body.contactEmail(),
                body.billingAddressText(),
                body.pickupMinPhotos(),
                body.deliveryMinPhotos(),
                body.signatureRequired(),
                body.documentPhotoRequired(),
                body.recipientNameRequired(),
                body.paperworkRequired(),
                body.paperworkReturnRequired(),
                body.palletReturnRequired(),
                body.noShare(),
                body.photoRetentionMonths()));
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateCustomerUseCase.class)
    ListCustomersUseCase.CustomerView update(@PathVariable UUID id, @Valid @RequestBody UpdateCustomerRequest body) {
        return updateCustomer.handle(new UpdateCustomerUseCase.Command(
                id,
                body.code(),
                body.name(),
                body.taxCode(),
                body.contactName(),
                body.contactPhone(),
                body.contactEmail(),
                body.billingAddressText(),
                body.pickupMinPhotos(),
                body.deliveryMinPhotos(),
                body.signatureRequired(),
                body.documentPhotoRequired(),
                body.recipientNameRequired(),
                body.paperworkRequired(),
                body.paperworkReturnRequired(),
                body.palletReturnRequired(),
                body.noShare(),
                body.photoRetentionMonths(),
                body.archived(),
                body.version()));
    }

    @GetMapping("/{id}/notification-settings")
    @UseCaseEndpoint(GetCustomerNotificationSettingsUseCase.class)
    GetCustomerNotificationSettingsUseCase.NotificationSettingsView getNotificationSettings(@PathVariable UUID id) {
        return getNotificationSettings.handle(id);
    }

    @PutMapping("/{id}/notification-settings")
    @UseCaseEndpoint(UpdateCustomerNotificationSettingsUseCase.class)
    GetCustomerNotificationSettingsUseCase.NotificationSettingsView updateNotificationSettings(
            @PathVariable UUID id, @Valid @RequestBody NotificationSettingsRequest body) {
        return updateNotificationSettings.handle(new UpdateCustomerNotificationSettingsUseCase.Command(
                id, body.emailEnabled(), body.emails(), body.events(), body.version()));
    }

    @GetMapping("/{id}/parties")
    @UseCaseEndpoint(ListCustomerPartiesUseCase.class)
    List<ListCustomerPartiesUseCase.PartyView> listParties(
            @PathVariable UUID id, @RequestParam(defaultValue = "false") boolean includeArchived) {
        return listParties.handle(id, includeArchived);
    }

    @PostMapping("/{id}/parties")
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateCustomerPartyUseCase.class)
    ListCustomerPartiesUseCase.PartyView createParty(
            @PathVariable UUID id, @Valid @RequestBody CreatePartyRequest body) {
        return createParty.handle(new CreateCustomerPartyUseCase.Command(
                id, body.code(), body.name(), body.kind(), body.contactName(), body.contactPhone()));
    }

    @PutMapping("/{id}/parties/{partyId}")
    @UseCaseEndpoint(UpdateCustomerPartyUseCase.class)
    ListCustomerPartiesUseCase.PartyView updateParty(
            @PathVariable UUID id, @PathVariable UUID partyId, @Valid @RequestBody UpdatePartyRequest body) {
        return updateParty.handle(new UpdateCustomerPartyUseCase.Command(
                id,
                partyId,
                body.code(),
                body.name(),
                body.kind(),
                body.contactName(),
                body.contactPhone(),
                body.archived(),
                body.version()));
    }
}
