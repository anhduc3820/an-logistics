package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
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
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-04: cập nhật khách hàng ({@code PUT /customers/{id}}), xoá cache {@code customer-proof-rules}. */
@Component
public class UpdateCustomerUseCase {

    public record Command(
            UUID id,
            String code,
            String name,
            @Nullable String taxCode,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable String contactEmail,
            @Nullable String billingAddressText,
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
            long expectedVersion) {}

    private final CompanyContext context;
    private final CustomerStore store;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    UpdateCustomerUseCase(CompanyContext context, CustomerStore store, ApplicationEventPublisher events, Clock clock) {
        this.context = context;
        this.store = store;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.MASTERDATA_WRITE)
    @Transactional
    public ListCustomersUseCase.CustomerView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var existing = store.findCustomer(companyId, cmd.id())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        if (existing.version() != cmd.expectedVersion()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        CustomerProofPolicy.validate(cmd.pickupMinPhotos(), cmd.deliveryMinPhotos(), cmd.photoRetentionMonths());
        var contactEmail = EmailAddress.optional("contactEmail", cmd.contactEmail());
        var code = cmd.code().trim().toUpperCase(Locale.ROOT);
        if (store.customerCodeExists(companyId, code, cmd.id())) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("code", "DUPLICATE_CODE", "Mã khách hàng đã tồn tại")));
        }

        var now = clock.instant();
        Instant archivedAt = cmd.archived() ? (existing.archivedAt() == null ? now : existing.archivedAt()) : null;
        var updated = new CustomerStore.CustomerRow(
                existing.id(),
                companyId,
                code,
                cmd.name().trim(),
                cmd.taxCode(),
                cmd.contactName(),
                cmd.contactPhone(),
                contactEmail,
                cmd.billingAddressText(),
                cmd.pickupMinPhotos(),
                cmd.deliveryMinPhotos(),
                cmd.signatureRequired(),
                cmd.documentPhotoRequired(),
                cmd.recipientNameRequired(),
                cmd.paperworkRequired(),
                cmd.paperworkReturnRequired(),
                cmd.palletReturnRequired() == null ? existing.palletReturnRequired() : cmd.palletReturnRequired(),
                cmd.noShare(),
                cmd.photoRetentionMonths(),
                archivedAt,
                existing.version() + 1);
        if (store.updateCustomer(updated, cmd.expectedVersion(), now, actorId) == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        events.publishEvent(new AuditRecord(
                companyId,
                "CUSTOMER_UPDATED",
                "Customer",
                existing.id(),
                Map.of("code", existing.code(), "name", existing.name(), "archived", existing.archivedAt() != null),
                Map.of("code", updated.code(), "name", updated.name(), "archived", archivedAt != null),
                null,
                null));
        return ListCustomersUseCase.CustomerView.from(updated);
    }
}
