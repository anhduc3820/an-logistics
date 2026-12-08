package vn.anlogistics.tms.execution.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Chuyến của tài xế và thay đổi kể từ lần đồng bộ trước ({@code GET /driver/trips?since=}, DRV-02, BR-19). */
@Component
public class GetDriverTripsUseCase {

    private final CompanyContext context;
    private final DispatchApi dispatch;
    private final SettingsApi settings;
    private final Clock clock;

    GetDriverTripsUseCase(CompanyContext context, DispatchApi dispatch, SettingsApi settings, Clock clock) {
        this.context = context;
        this.dispatch = dispatch;
        this.settings = settings;
        this.clock = clock;
    }

    @RequiresPermission(Permission.DRIVER_SELF)
    @Transactional(readOnly = true)
    public DispatchApi.DriverTripsPage handle(@Nullable String since) {
        UUID companyId = context.requireCompanyId();
        UUID userId = context.currentActor().map(Actor::userId).orElseThrow();
        return dispatch.driverTrips(companyId, userId, since, historyFrom(settings, companyId, clock));
    }

    /** Chuyến hoàn thành còn xem được tính từ mốc này (BR-19, {@code driver.history_days}). */
    static Instant historyFrom(SettingsApi settings, UUID companyId, Clock clock) {
        return Instant.now(clock).minus(Duration.ofDays(settings.get(companyId, SettingKey.DRIVER_HISTORY_DAYS)));
    }
}
