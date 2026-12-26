package vn.anlogistics.tms.execution.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.AuditRecord;

class AutoCloseIdleShiftsJobTest {

    private static final Instant NOW = Instant.parse("2026-12-06T05:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    /** TC-115-U2: giờ kết thúc là thao tác cuối, lúc đóng ghi riêng và vào nhật ký (Đ-73). */
    @Test
    void BR27_autoClosesAfterIdleAtTheLastActivity() {
        var shiftStore = mock(ShiftStore.class);
        var settingsApi = mock(SettingsApi.class);
        var tripChecker = mock(ActiveTripChecker.class);
        var events = mock(ApplicationEventPublisher.class);

        UUID companyId = UUID.randomUUID();
        UUID driverUserId = UUID.randomUUID();
        UUID shiftId = UUID.randomUUID();
        var idleShift = new ShiftStore.ShiftRow(
                shiftId, companyId, driverUserId, NOW.minusSeconds(10800), NOW.minusSeconds(7200), null, null);

        when(shiftStore.findAllOpenShifts()).thenReturn(List.of(idleShift));
        when(settingsApi.get(companyId, SettingKey.SHIFT_AUTO_CLOSE_IDLE_H)).thenReturn(2);
        when(tripChecker.hasTripInProgress(companyId, driverUserId)).thenReturn(false);
        when(shiftStore.closeShift(shiftId, NOW.minusSeconds(7200), NOW, "AUTO_IDLE", null))
                .thenReturn(true);

        var job = new AutoCloseIdleShiftsJob(shiftStore, settingsApi, tripChecker, events, FIXED_CLOCK);
        job.closeIdleShifts();

        verify(shiftStore).closeShift(shiftId, NOW.minusSeconds(7200), NOW, "AUTO_IDLE", null);
        verify(events)
                .publishEvent(new AuditRecord(
                        companyId,
                        "SHIFT_AUTO_CLOSED",
                        "Shift",
                        shiftId,
                        null,
                        Map.of("endedAt", NOW.minusSeconds(7200), "closedAt", NOW),
                        null,
                        null));
    }

    @Test
    void BR27_doesNotCloseWithTripInProgress() {
        var shiftStore = mock(ShiftStore.class);
        var settingsApi = mock(SettingsApi.class);
        var tripChecker = mock(ActiveTripChecker.class);
        var events = mock(ApplicationEventPublisher.class);

        UUID companyId = UUID.randomUUID();
        UUID driverUserId = UUID.randomUUID();
        UUID shiftId = UUID.randomUUID();
        var activeShift = new ShiftStore.ShiftRow(
                shiftId, companyId, driverUserId, NOW.minusSeconds(18000), NOW.minusSeconds(14400), null, null);

        when(shiftStore.findAllOpenShifts()).thenReturn(List.of(activeShift));
        when(settingsApi.get(companyId, SettingKey.SHIFT_AUTO_CLOSE_IDLE_H)).thenReturn(2);
        when(tripChecker.hasTripInProgress(companyId, driverUserId)).thenReturn(true);

        var job = new AutoCloseIdleShiftsJob(shiftStore, settingsApi, tripChecker, events, FIXED_CLOCK);
        job.closeIdleShifts();

        verify(shiftStore, never()).closeShift(any(), any(), any(), any(), any());
        verifyNoInteractions(events);
    }
}
