package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.domain.CustomerProofPolicy;
import vn.anlogistics.tms.masterdata.domain.EmailAddress;
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-04: tạo khách hàng mới kèm yêu cầu bằng chứng và chứng từ gốc ({@code POST /customers}). */
@Component
public class CreateCustomerUseCase {

    public record Command(
            String code,
            String name,
            @Nullable String taxCode,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable String contactEmail,
            @Nullable String billingAddressText,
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

    private final CompanyContext context;
    private final CustomerStore store;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    CreateCustomerUseCase(
            CompanyContext context,
            CustomerStore store,
            IdGenerator ids,
            ApplicationEventPublisher events,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.ids = ids;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.MASTERDATA_WRITE)
    @Transactional
    public ListCustomersUseCase.CustomerView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        short pickupMin =
                cmd.pickupMinPhotos() == null ? CustomerProofPolicy.DEFAULT_PICKUP_MIN_PHOTOS : cmd.pickupMinPhotos();
        short deliveryMin = cmd.deliveryMinPhotos() == null
                ? CustomerProofPolicy.DEFAULT_DELIVERY_MIN_PHOTOS
                : cmd.deliveryMinPhotos();
        CustomerProofPolicy.validate(pickupMin, deliveryMin, cmd.photoRetentionMonths());
        var contactEmail = EmailAddress.optional("contactEmail", cmd.contactEmail());
        var code = cmd.code().trim().toUpperCase(Locale.ROOT);
        if (store.customerCodeExists(companyId, code, null)) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("code", "DUPLICATE_CODE", "Mã khách hàng đã tồn tại")));
        }

        var row = new CustomerStore.CustomerRow(
                ids.newId(),
                companyId,
                code,
                cmd.name().trim(),
                cmd.taxCode(),
                cmd.contactName(),
                cmd.contactPhone(),
                contactEmail,
                cmd.billingAddressText(),
                pickupMin,
                deliveryMin,
                Boolean.TRUE.equals(cmd.signatureRequired()),
                Boolean.TRUE.equals(cmd.documentPhotoRequired()),
                cmd.recipientNameRequired() == null
                        ? CustomerProofPolicy.DEFAULT_RECIPIENT_NAME_REQUIRED
                        : cmd.recipientNameRequired(),
                Boolean.TRUE.equals(cmd.paperworkRequired()),
                Boolean.TRUE.equals(cmd.paperworkReturnRequired()),
                Boolean.TRUE.equals(cmd.palletReturnRequired()),
                Boolean.TRUE.equals(cmd.noShare()),
                cmd.photoRetentionMonths(),
                null,
                0);
        store.insertCustomer(row, clock.instant(), actorId);
        events.publishEvent(new AuditRecord(
                companyId,
                "CUSTOMER_CREATED",
                "Customer",
                row.id(),
                null,
                Map.of("code", row.code(), "name", row.name()),
                null,
                null));
        return ListCustomersUseCase.CustomerView.from(row);
    }
}
