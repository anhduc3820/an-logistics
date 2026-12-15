package vn.anlogistics.tms.masterdata.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-07: cấu hình thông báo email của khách ({@code GET /customers/{id}/notification-settings}). */
@Component
public class GetCustomerNotificationSettingsUseCase {

    public record NotificationSettingsView(
            boolean emailEnabled, List<String> emails, List<String> events, long version) {

        static NotificationSettingsView from(CustomerStore.NotificationSettingsRow row) {
            return new NotificationSettingsView(row.emailEnabled(), row.emails(), row.events(), row.version());
        }
    }

    private final CompanyContext context;
    private final CustomerStore store;

    GetCustomerNotificationSettingsUseCase(CompanyContext context, CustomerStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.MASTERDATA_READ)
    public NotificationSettingsView handle(UUID customerId) {
        return store.findNotificationSettings(context.requireCompanyId(), customerId)
                .map(NotificationSettingsView::from)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
    }
}
