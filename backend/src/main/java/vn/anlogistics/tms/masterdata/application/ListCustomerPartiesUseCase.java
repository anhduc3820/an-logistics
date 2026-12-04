package vn.anlogistics.tms.masterdata.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-04: danh sách bên gửi/nhận của một khách hàng ({@code GET /customers/{id}/parties}). */
@Component
public class ListCustomerPartiesUseCase {

    public record PartyView(
            UUID id,
            UUID customerId,
            @Nullable String code,
            String name,
            String kind,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant archivedAt,
            long version) {

        static PartyView from(CustomerStore.PartyRow p) {
            return new PartyView(
                    p.id(),
                    p.customerId(),
                    p.code(),
                    p.name(),
                    p.kind(),
                    p.contactName(),
                    p.contactPhone(),
                    p.archivedAt(),
                    p.version());
        }
    }

    private final CompanyContext context;
    private final CustomerStore store;

    ListCustomerPartiesUseCase(CompanyContext context, CustomerStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public List<PartyView> handle(UUID customerId, boolean includeArchived) {
        var companyId = context.requireCompanyId();
        store.findCustomer(companyId, customerId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        return store.listParties(companyId, customerId, includeArchived).stream()
                .map(PartyView::from)
                .toList();
    }
}
