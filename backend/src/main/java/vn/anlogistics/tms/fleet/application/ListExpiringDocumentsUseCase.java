package vn.anlogistics.tms.fleet.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentStore;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Giấy tờ đã hết hạn và sắp hết hạn trong mốc nhắc xa nhất ({@code GET /fleet/expiring-documents}, FLM-01). */
@Component
public class ListExpiringDocumentsUseCase {

    /** @param ownerLabel biển số xe hoặc họ tên tài xế */
    public record ExpiringDocumentView(
            UUID documentId,
            String ownerType,
            UUID ownerId,
            @Nullable String ownerLabel,
            String docTypeName,
            LocalDate expiresOn,
            int daysLeft) {}

    private final CompanyContext context;
    private final ComplianceDocumentStore documents;
    private final SettingsApi settings;
    private final IdentityApi identity;
    private final Clock clock;

    ListExpiringDocumentsUseCase(
            CompanyContext context,
            ComplianceDocumentStore documents,
            SettingsApi settings,
            IdentityApi identity,
            Clock clock) {
        this.context = context;
        this.documents = documents;
        this.settings = settings;
        this.identity = identity;
        this.clock = clock;
    }

    @RequiresPermission(Permission.FLEET_READ)
    @Transactional(readOnly = true)
    public List<ExpiringDocumentView> handle() {
        UUID companyId = context.requireCompanyId();
        LocalDate today = LocalDate.ofInstant(clock.instant(), BusinessTime.BUSINESS_ZONE);
        int horizon = settings.get(companyId, SettingKey.FLEET_REMINDER_DAYS).stream()
                .mapToInt(Integer::intValue)
                .max()
                .orElse(0);
        return documents.findExpiring(companyId, today.plusDays(horizon)).stream()
                .map(d -> new ExpiringDocumentView(
                        d.id(), d.ownerType(), d.ownerId(), label(companyId, d), d.docTypeName(), d.expiresOn(), (int)
                                ChronoUnit.DAYS.between(today, d.expiresOn())))
                .toList();
    }

    private @Nullable String label(UUID companyId, ComplianceDocumentStore.Expiring document) {
        UUID userId = document.driverUserId();
        if (userId == null) {
            return document.plate();
        }
        return identity.findUserProfile(companyId, userId)
                .map(IdentityApi.UserProfile::fullName)
                .orElse(null);
    }
}
