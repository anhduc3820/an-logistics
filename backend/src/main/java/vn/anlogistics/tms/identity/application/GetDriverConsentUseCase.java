package vn.anlogistics.tms.identity.application;

import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.domain.LocationConsentPolicy;
import vn.anlogistics.tms.identity.infrastructure.ConsentStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-06: đọc trạng thái đồng ý hiện tại của tài xế ({@code GET /driver/consents}). */
@Component
public class GetDriverConsentUseCase {

    private final CompanyContext context;
    private final ConsentStore store;

    GetDriverConsentUseCase(CompanyContext context, ConsentStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.DRIVER_SELF)
    public RecordDriverConsentUseCase.ConsentStatus handle() {
        var companyId = context.requireCompanyId();
        var userId = context.currentActor().map(Actor::userId).orElseThrow();
        var currentVersion = LocationConsentPolicy.CURRENT_VERSION;
        var active = store.findActive(companyId, userId);
        boolean effective = active.filter(row ->
                        LocationConsentPolicy.isEffectiveFor(row.policyVersion(), row.withdrawnAt(), currentVersion))
                .isPresent();
        return new RecordDriverConsentUseCase.ConsentStatus(
                effective,
                currentVersion,
                active.map(ConsentStore.ConsentRow::policyVersion).orElse(null),
                active.map(ConsentStore.ConsentRow::grantedAt).orElse(null),
                LocationConsentPolicy.DRAFT_SUMMARY_VI);
    }
}
