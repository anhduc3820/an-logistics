package vn.anlogistics.tms.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.events.settlement.PeriodDiscrepancyDetected;
import vn.anlogistics.tms.shared.security.Permission;

/** ENG-402 (BR-24, Đ-68): báo người chốt kỳ một lần cho mỗi kỳ trong một ngày nghiệp vụ. */
class SettlementNotificationListenerTest {

    private static final UUID COMPANY = UUID.randomUUID();
    private static final UUID ACCOUNTANT = UUID.randomUUID();
    private static final UUID PERIOD = UUID.randomUUID();

    private final Notifier notifier = mock(Notifier.class);
    private final IdentityApi identity = mock(IdentityApi.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final Set<String> processed = new HashSet<>();
    private final SettlementNotificationListener listener =
            new SettlementNotificationListener((name, id) -> processed.add(name + id), notifier, identity, settings);

    @BeforeEach
    void setUp() {
        when(settings.get(COMPANY, SettingKey.BUSINESS_DAY_CUTOFF_TIME)).thenReturn("04:00");
        when(identity.userIdsWithPermission(COMPANY, Permission.PERIOD_CLOSE)).thenReturn(List.of(ACCOUNTANT));
    }

    @Test
    void BR24_oneMessagePerPeriodAndBusinessDay() {
        listener.on(detected(PERIOD, "2026-12-25T03:00:00Z"));
        listener.on(detected(PERIOD, "2026-12-25T09:00:00Z"));
        // 02:00 ngày 26 giờ Việt Nam còn thuộc ngày nghiệp vụ 25
        listener.on(detected(PERIOD, "2026-12-25T19:00:00Z"));
        verify(notifier, Mockito.times(1)).notify(any());

        listener.on(detected(PERIOD, "2026-12-25T21:30:00Z"));
        verify(notifier, Mockito.times(2)).notify(any());
        listener.on(detected(UUID.randomUUID(), "2026-12-25T21:30:00Z"));
        verify(notifier, Mockito.times(3)).notify(any());
    }

    @Test
    void BR24_messageNamesThePeriodOnly() {
        listener.on(detected(PERIOD, "2026-12-25T03:00:00Z"));

        var message = ArgumentCaptor.forClass(Notifier.Message.class);
        verify(notifier).notify(message.capture());
        assertThat(message.getValue().title())
                .isEqualTo("Có thay đổi sau khi chốt kỳ đối soát 01/11/2026 – 30/11/2026");
        assertThat(message.getValue().userId()).isEqualTo(ACCOUNTANT);
        assertThat(message.getValue().refId()).isEqualTo(PERIOD);
    }

    private static PeriodDiscrepancyDetected detected(UUID periodId, String at) {
        return new PeriodDiscrepancyDetected(
                UUID.randomUUID(),
                Instant.parse(at),
                COMPANY,
                periodId,
                UUID.randomUUID(),
                LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 11, 30));
    }
}
