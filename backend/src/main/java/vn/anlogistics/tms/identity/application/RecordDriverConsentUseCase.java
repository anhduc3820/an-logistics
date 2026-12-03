package vn.anlogistics.tms.identity.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.domain.ConsentAction;
import vn.anlogistics.tms.identity.domain.LocationConsentPolicy;
import vn.anlogistics.tms.identity.infrastructure.ConsentStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.RequestMetadata;
import vn.anlogistics.tms.shared.events.identity.ConsentGranted;
import vn.anlogistics.tms.shared.events.identity.ConsentWithdrawn;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * PLT-06 / BR-28: tài xế đồng ý hoặc rút đồng ý xử lý dữ liệu vị trí ({@code POST /driver/consents}); phát
 * {@link ConsentGranted} / {@link ConsentWithdrawn} qua outbox (Đ-05, Đ-24).
 */
@Component
public class RecordDriverConsentUseCase {

    public record Command(
            ConsentAction action,
            @Nullable String policyVersion,
            @Nullable UUID deviceId) {}

    public record ConsentStatus(
            boolean consented,
            String currentPolicyVersion,
            @Nullable String grantedPolicyVersion,
            @Nullable Instant grantedAt,
            String policySummary) {}

    private final CompanyContext context;
    private final ConsentStore store;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    RecordDriverConsentUseCase(
            CompanyContext context,
            ConsentStore store,
            IdGenerator ids,
            ApplicationEventPublisher events,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.ids = ids;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.DRIVER_SELF)
    @Transactional
    public ConsentStatus handle(Command command) {
        var companyId = context.requireCompanyId();
        var userId = context.currentActor().map(Actor::userId).orElseThrow();
        var now = clock.instant();
        var currentVersion = LocationConsentPolicy.CURRENT_VERSION;

        if (command.action() == ConsentAction.GRANT) {
            if (!currentVersion.equals(command.policyVersion())) {
                throw new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation(
                                "policyVersion",
                                "STALE_POLICY_VERSION",
                                "Phiên bản chính sách hiện hành là " + currentVersion)));
            }
            var active = store.findActive(companyId, userId);
            if (active.isPresent()
                    && LocationConsentPolicy.isEffectiveFor(
                            active.get().policyVersion(), active.get().withdrawnAt(), currentVersion)) {
                return new ConsentStatus(
                        true,
                        currentVersion,
                        active.get().policyVersion(),
                        active.get().grantedAt(),
                        LocationConsentPolicy.DRAFT_SUMMARY_VI);
            }
            if (active.isPresent()) {
                store.withdrawActive(companyId, userId, now);
            }
            var id = ids.newId();
            store.insertGrant(
                    id, companyId, userId, currentVersion, now, command.deviceId(), RequestMetadata.clientIp());
            events.publishEvent(new ConsentGranted(
                    ids.newId(), now, companyId, ConsentGranted.CURRENT_SCHEMA_VERSION, userId, currentVersion, now));
            events.publishEvent(new AuditRecord(
                    companyId,
                    "CONSENT_GRANTED",
                    "Consent",
                    id,
                    null,
                    Map.of("policyVersion", currentVersion),
                    null,
                    null));
            return new ConsentStatus(true, currentVersion, currentVersion, now, LocationConsentPolicy.DRAFT_SUMMARY_VI);
        }

        // WITHDRAW (BR-28): có hiệu lực ngay và phát ConsentWithdrawn
        var active = store.findActive(companyId, userId);
        var versionToReport = active.map(ConsentStore.ConsentRow::policyVersion).orElse(currentVersion);
        if (active.isPresent()) {
            store.withdrawActive(companyId, userId, now);
            events.publishEvent(new ConsentWithdrawn(
                    ids.newId(),
                    now,
                    companyId,
                    ConsentWithdrawn.CURRENT_SCHEMA_VERSION,
                    userId,
                    versionToReport,
                    now));
            events.publishEvent(new AuditRecord(
                    companyId,
                    "CONSENT_WITHDRAWN",
                    "Consent",
                    active.get().id(),
                    Map.of("policyVersion", versionToReport),
                    Map.of("withdrawnAt", now.toString()),
                    null,
                    null));
        }
        return new ConsentStatus(false, currentVersion, null, null, LocationConsentPolicy.DRAFT_SUMMARY_VI);
    }
}
