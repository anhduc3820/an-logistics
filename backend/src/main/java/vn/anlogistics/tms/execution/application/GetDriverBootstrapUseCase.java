package vn.anlogistics.tms.execution.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.execution.domain.AppVersionComparator;
import vn.anlogistics.tms.execution.infrastructure.ConsentLookupStore;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Use case {@code GET /api/v1/driver/bootstrap}: một lần gọi khi mở ứng dụng tài xế, trả ca đang mở, tham số vận hành,
 * danh mục lý do đang hoạt động và trạng thái đồng ý xử lý vị trí (DRV-01, PLT-06, Đ-03, Đ-27).
 */
@Service
public class GetDriverBootstrapUseCase {

    private final ShiftStore shiftStore;
    private final ConsentLookupStore consentLookupStore;
    private final SettingsApi settingsApi;
    private final Clock clock;
    private final @Nullable String vapidPublicKey;

    public GetDriverBootstrapUseCase(
            ShiftStore shiftStore,
            ConsentLookupStore consentLookupStore,
            SettingsApi settingsApi,
            Clock clock,
            @Value("${tms.push.vapid.public-key:}") String vapidPublicKey) {
        this.shiftStore = shiftStore;
        this.consentLookupStore = consentLookupStore;
        this.settingsApi = settingsApi;
        this.clock = clock;
        this.vapidPublicKey = vapidPublicKey.isBlank() ? null : vapidPublicKey;
    }

    public record OpenShiftInfo(UUID id, Instant startedAt, Instant lastActivityAt) {}

    public record DriverAppSettings(
            int syncPendingWarnMin,
            String driverMinAppVersion,
            String sosHotline,
            int driverHistoryDays,
            int shiftAutoCloseIdleH) {}

    public record ConsentInfo(
            boolean active,
            @Nullable String policyVersion,
            @Nullable Instant grantedAt,
            @Nullable Instant withdrawnAt) {}

    public record BootstrapResult(
            @Nullable OpenShiftInfo openShift,
            DriverAppSettings settings,
            List<SettingsApi.ReasonCodeSummary> reasonCodes,
            ConsentInfo consent,
            Instant serverTime,
            @Nullable String vapidPublicKey) {}

    @RequiresPermission(Permission.DRIVER_SELF)
    @Transactional(readOnly = true)
    public BootstrapResult execute(@Nullable String appVersionHeader, Actor actor) {
        UUID companyId = actor.companyId();
        String minAppVersion = settingsApi.get(companyId, SettingKey.DRIVER_MIN_APP_VERSION);
        if (!AppVersionComparator.isSupported(appVersionHeader, minAppVersion)) {
            throw new BusinessRuleViolation(
                    ErrorCode.APP_VERSION_UNSUPPORTED,
                    List.of(new FieldViolation(
                            "X-App-Version",
                            "OUTDATED",
                            "Phiên bản ứng dụng đã cũ, cần cập nhật tối thiểu " + minAppVersion)));
        }

        OpenShiftInfo openShift = shiftStore
                .findOpenShift(companyId, actor.userId())
                .map(row -> new OpenShiftInfo(row.id(), row.startedAt(), row.lastActivityAt()))
                .orElse(null);

        var settings = new DriverAppSettings(
                settingsApi.get(companyId, SettingKey.SYNC_PENDING_WARN_MIN),
                minAppVersion,
                settingsApi.get(companyId, SettingKey.SOS_HOTLINE),
                settingsApi.get(companyId, SettingKey.DRIVER_HISTORY_DAYS),
                settingsApi.get(companyId, SettingKey.SHIFT_AUTO_CLOSE_IDLE_H));

        List<SettingsApi.ReasonCodeSummary> reasonCodes = settingsApi.listActiveReasonCodes(companyId);

        ConsentInfo consent = consentLookupStore
                .find(companyId, actor.userId())
                .map(row -> new ConsentInfo(row.isActive(), row.policyVersion(), row.grantedAt(), row.withdrawnAt()))
                .orElse(new ConsentInfo(false, null, null, null));

        return new BootstrapResult(openShift, settings, reasonCodes, consent, Instant.now(clock), vapidPublicKey);
    }
}
