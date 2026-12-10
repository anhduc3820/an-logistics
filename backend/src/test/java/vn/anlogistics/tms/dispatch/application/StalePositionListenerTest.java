package vn.anlogistics.tms.dispatch.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.tracking.VehiclePositionStale;

class StalePositionListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-10T03:00:00Z");

    private final ProcessedEventRegistry processed = mock(ProcessedEventRegistry.class);
    private final WorkItemStore store = mock(WorkItemStore.class);
    private final IdGenerator ids = mock(IdGenerator.class);

    private final StalePositionListener listener = new StalePositionListener(
            processed, store, ids, Clock.fixed(NOW, ZoneOffset.UTC), mock(ApplicationEventPublisher.class));

    @Test
    void TRK02_redeliveredStaleEventOpensOneWorkItem() {
        when(processed.firstTime(any(), any())).thenReturn(true, false);
        when(ids.newId()).thenReturn(UUID.randomUUID());
        var event = new VehiclePositionStale(
                UUID.randomUUID(), NOW, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null);

        listener.on(event);
        listener.on(event);

        verify(store, times(1)).openStalePosition(any(), any(), any(), any(), any());
    }
}
