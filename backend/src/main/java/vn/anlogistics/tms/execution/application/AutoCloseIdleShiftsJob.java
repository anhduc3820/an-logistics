package vn.anlogistics.tms.execution.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.execution.domain.ShiftPolicy;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Việc nền tự đóng ca nhàn rỗi theo BR-27: chạy mỗi 15 phút (giờ nghiệp vụ {@code Asia/Ho_Chi_Minh}), đóng ca mở khi
 * không còn chuyến {@code IN_PROGRESS} và đã quá {@code shift.auto_close_idle_h} giờ kể từ thao tác cuối. Giờ kết thúc ca là thao tác cuối (Đ-73).
 */
@Component
class AutoCloseIdleShiftsJob {

    private static final Logger log = LoggerFactory.getLogger(AutoCloseIdleShiftsJob.class);

    private final ShiftStore shiftStore;
    private final SettingsApi settingsApi;
    private final ActiveTripChecker activeTripChecker;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    AutoCloseIdleShiftsJob(
            ShiftStore shiftStore,
            SettingsApi settingsApi,
            ActiveTripChecker activeTripChecker,
            ApplicationEventPublisher events,
            Clock clock) {
        this.shiftStore = shiftStore;
        this.settingsApi = settingsApi;
        this.activeTripChecker = activeTripChecker;
        this.events = events;
        this.clock = clock;
    }

    @SystemOnly
    @Transactional
    @Scheduled(cron = "0 */15 * * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "execution.autoCloseIdleShifts", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    void closeIdleShifts() {
        Instant now = Instant.now(clock);
        int closed = 0;
        for (ShiftStore.ShiftRow shift : shiftStore.findAllOpenShifts()) {
            int idleHours = settingsApi.get(shift.companyId(), SettingKey.SHIFT_AUTO_CLOSE_IDLE_H);
            boolean hasTripInProgress = activeTripChecker.hasTripInProgress(shift.companyId(), shift.driverUserId());
            if (ShiftPolicy.shouldAutoClose(shift.lastActivityAt(), now, idleHours, hasTripInProgress)) {
                if (shiftStore.closeShift(shift.id(), shift.lastActivityAt(), now, "AUTO_IDLE", null)) {
                    closed++;
                    events.publishEvent(new AuditRecord(
                            shift.companyId(),
                            "SHIFT_AUTO_CLOSED",
                            "Shift",
                            shift.id(),
                            null,
                            Map.of("endedAt", shift.lastActivityAt(), "closedAt", now),
                            null,
                            null));
                }
            }
        }
        if (closed > 0) {
            log.info("Auto-closed {} idle driver shift(s)", closed);
        }
    }
}
