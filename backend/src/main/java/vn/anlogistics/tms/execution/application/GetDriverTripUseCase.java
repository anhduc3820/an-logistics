package vn.anlogistics.tms.execution.application;

import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Một chuyến của tài xế ({@code GET /driver/trips/{id}}); không được xem thì 404 (BR-19). */
@Component
public class GetDriverTripUseCase {

    private final CompanyContext context;
    private final DispatchApi dispatch;
    private final SettingsApi settings;
    private final Clock clock;

    GetDriverTripUseCase(CompanyContext context, DispatchApi dispatch, SettingsApi settings, Clock clock) {
        this.context = context;
        this.dispatch = dispatch;
        this.settings = settings;
        this.clock = clock;
    }

    @RequiresPermission(Permission.DRIVER_SELF)
    @Transactional(readOnly = true)
    public DispatchApi.DriverTrip handle(UUID tripId) {
        UUID companyId = context.requireCompanyId();
        UUID userId = context.currentActor().map(Actor::userId).orElseThrow();
        return dispatch.driverTrip(
                        companyId, userId, tripId, GetDriverTripsUseCase.historyFrom(settings, companyId, clock))
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
    }
}
