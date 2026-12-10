package vn.anlogistics.tms.documents.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.documents.infrastructure.PaperworkStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.order.OrderCreated;

class PaperworkListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-10T03:00:00Z");

    private final ProcessedEventRegistry processed = mock(ProcessedEventRegistry.class);
    private final PaperworkStore store = mock(PaperworkStore.class);
    private final IdGenerator ids = mock(IdGenerator.class);

    private final PaperworkListener listener = new PaperworkListener(
            processed,
            store,
            mock(PaperworkTransitions.class),
            mock(OrderApi.class),
            ids,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void BR20_redeliveredOrderCreatedKeepsOnePaperworkRow() {
        when(processed.firstTime(any(), any())).thenReturn(true, false);
        when(ids.newId()).thenReturn(UUID.randomUUID());
        var event = mock(OrderCreated.class);
        when(event.eventId()).thenReturn(UUID.randomUUID());
        when(event.companyId()).thenReturn(UUID.randomUUID());
        when(event.orderId()).thenReturn(UUID.randomUUID());
        when(event.customerId()).thenReturn(UUID.randomUUID());
        when(event.paperworkRequired()).thenReturn(true);

        listener.on(event);
        listener.on(event);

        verify(store, times(1)).insert(any(), any(), any(), any(), any(), anyBoolean(), any());
    }
}
