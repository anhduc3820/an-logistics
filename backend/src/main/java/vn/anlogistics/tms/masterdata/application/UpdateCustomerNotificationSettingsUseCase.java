package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.domain.NotificationSettingsPolicy;
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.masterdata.CustomerNotificationSettingsChanged;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * PLT-07: đổi cấu hình thông báo email của khách ({@code PUT /customers/{id}/notification-settings}). Phát
 * {@code CustomerNotificationSettingsChanged} để {@code notification} giữ bản sao (Đ-47, Đ-54). Nhật ký kiểm toán không
 * ghi địa chỉ email, chỉ ghi số lượng.
 */
@Component
public class UpdateCustomerNotificationSettingsUseCase {

    public record Command(
            UUID customerId, boolean emailEnabled, List<String> emails, List<String> events, long expectedVersion) {}

    private final CompanyContext context;
    private final CustomerStore store;
    private final ApplicationEventPublisher publisher;
    private final IdGenerator ids;
    private final Clock clock;

    UpdateCustomerNotificationSettingsUseCase(
            CompanyContext context,
            CustomerStore store,
            ApplicationEventPublisher publisher,
            IdGenerator ids,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.publisher = publisher;
        this.ids = ids;
        this.clock = clock;
    }

    @RequiresPermission(Permission.MASTERDATA_WRITE)
    @Transactional
    public GetCustomerNotificationSettingsUseCase.NotificationSettingsView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var existing = store.findNotificationSettings(companyId, cmd.customerId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        if (existing.version() != cmd.expectedVersion()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        var clean = NotificationSettingsPolicy.normalize(cmd.emailEnabled(), cmd.emails(), cmd.events());
        var now = clock.instant();
        if (store.updateNotificationSettings(
                        companyId,
                        cmd.customerId(),
                        cmd.emailEnabled(),
                        clean.emails(),
                        clean.events(),
                        cmd.expectedVersion(),
                        now,
                        actorId)
                == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        publisher.publishEvent(new AuditRecord(
                companyId,
                "CUSTOMER_NOTIFICATION_SETTINGS_UPDATED",
                "Customer",
                cmd.customerId(),
                Map.of(
                        "emailEnabled", existing.emailEnabled(),
                        "emailCount", existing.emails().size(),
                        "events", existing.events()),
                Map.of(
                        "emailEnabled", cmd.emailEnabled(),
                        "emailCount", clean.emails().size(),
                        "events", clean.events()),
                null,
                null));
        publisher.publishEvent(new CustomerNotificationSettingsChanged(
                ids.newId(), now, companyId, cmd.customerId(), cmd.emailEnabled(), clean.emails(), clean.events()));
        return new GetCustomerNotificationSettingsUseCase.NotificationSettingsView(
                cmd.emailEnabled(), clean.emails(), clean.events(), existing.version() + 1);
    }
}
