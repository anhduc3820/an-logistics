package vn.anlogistics.tms.masterdata.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-04: danh sách khách hàng, hỗ trợ tìm kiếm {@code pg_trgm} ({@code GET /customers}). */
@Component
public class ListCustomersUseCase {

    public record CustomerView(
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
            boolean palletReturnRequired,
            boolean noShare,
            @Nullable Short photoRetentionMonths,
            @Nullable Instant archivedAt,
            long version) {

        static CustomerView from(CustomerStore.CustomerRow c) {
            return new CustomerView(
                    c.id(),
                    c.code(),
                    c.name(),
                    c.taxCode(),
                    c.contactName(),
                    c.contactPhone(),
                    c.contactEmail(),
                    c.billingAddressText(),
                    c.pickupMinPhotos(),
                    c.deliveryMinPhotos(),
                    c.signatureRequired(),
                    c.documentPhotoRequired(),
                    c.recipientNameRequired(),
                    c.paperworkRequired(),
                    c.paperworkReturnRequired(),
                    c.palletReturnRequired(),
                    c.noShare(),
                    c.photoRetentionMonths(),
                    c.archivedAt(),
                    c.version());
        }
    }

    private final CompanyContext context;
    private final CustomerStore store;

    ListCustomersUseCase(CompanyContext context, CustomerStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public PageResult<CustomerView> handle(@Nullable String search, boolean includeArchived, int page, int size) {
        var result = store.listCustomers(context.requireCompanyId(), search, includeArchived, page, size);
        return new PageResult<>(
                result.items().stream().map(CustomerView::from).toList(), result.page(), result.size(), result.total());
    }
}
