package vn.anlogistics.tms.dispatch.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.dispatch.SosEscalated;

class SosEscalationJobTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    private final WorkItemStore store = mock(WorkItemStore.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final SosEscalationJob job =
            new SosEscalationJob(store, settings, ids, Clock.fixed(NOW, ZoneOffset.UTC), events);

    private final UUID company = UUID.randomUUID();

    private WorkItemStore.WaitingSos waiting(int minutesAgo) {
        var sos = new WorkItemStore.WaitingSos(company, UUID.randomUUID(), null, NOW.minusSeconds(minutesAgo * 60L));
        when(store.findWaitingSos()).thenReturn(List.of(sos));
        when(settings.get(company, SettingKey.SOS_ESCALATE_AFTER_MIN)).thenReturn(5);
        when(ids.newId()).thenReturn(UUID.randomUUID());
        return sos;
    }

    @Test
    void SOS_escalatesOnceAfterTimeout() {
        var sos = waiting(6);
        when(store.markEscalated(company, sos.id(), NOW)).thenReturn(true, false);

        job.escalate();
        job.escalate();

        verify(events).publishEvent(isA(SosEscalated.class));
    }

    @Test
    void SOS_noEscalationBeforeTimeout() {
        waiting(4);

        job.escalate();

        verify(store, never()).markEscalated(any(), any(), any());
        verify(events, never()).publishEvent(isA(SosEscalated.class));
    }
}
