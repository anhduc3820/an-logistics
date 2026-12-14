package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.execution.infrastructure.ConsentLookupStore;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;

class GetDriverBootstrapUseCaseTest {

    @Test
    void returnsTheVapidPublicKeyAndNullWhenUnset() {
        assertThat(bootstrap("BKey").vapidPublicKey()).isEqualTo("BKey");
        assertThat(bootstrap("").vapidPublicKey()).isNull();
    }

    private static GetDriverBootstrapUseCase.BootstrapResult bootstrap(String vapidPublicKey) {
        var shifts = mock(ShiftStore.class);
        when(shifts.findOpenShift(any(), any())).thenReturn(Optional.empty());
        var consents = mock(ConsentLookupStore.class);
        when(consents.find(any(), any())).thenReturn(Optional.empty());
        var settings = mock(SettingsApi.class);
        when(settings.get(any(), eq(SettingKey.DRIVER_MIN_APP_VERSION))).thenReturn("1.0.0");
        when(settings.get(any(), eq(SettingKey.SYNC_PENDING_WARN_MIN))).thenReturn(30);
        when(settings.get(any(), eq(SettingKey.SOS_HOTLINE))).thenReturn("");
        when(settings.get(any(), eq(SettingKey.DRIVER_HISTORY_DAYS))).thenReturn(7);
        when(settings.get(any(), eq(SettingKey.SHIFT_AUTO_CLOSE_IDLE_H))).thenReturn(2);
        var actor = mock(Actor.class);
        when(actor.companyId()).thenReturn(UUID.randomUUID());
        when(actor.userId()).thenReturn(UUID.randomUUID());
        return new GetDriverBootstrapUseCase(shifts, consents, settings, Clock.systemUTC(), vapidPublicKey)
                .execute("1.0.0", actor);
    }
}
