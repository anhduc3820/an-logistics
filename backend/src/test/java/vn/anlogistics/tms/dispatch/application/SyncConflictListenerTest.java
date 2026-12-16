package vn.anlogistics.tms.dispatch.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.execution.SyncConflictDetected;

/** BR-16: thao tác tài xế xung đột với thay đổi của điều phối thì tạo việc cần xử lý, không sửa sự kiện. */
class SyncConflictListenerTest {

    private final Instant now = Instant.parse("2026-12-09T04:00:00Z");
    private final ProcessedEventRegistry processed = mock(ProcessedEventRegistry.class);
    private final WorkItemStore store = mock(WorkItemStore.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final SyncConflictListener listener =
            new SyncConflictListener(processed, store, ids, Clock.fixed(now, ZoneOffset.UTC), events);

    private SyncConflictDetected conflict(UUID tripId) {
        return new SyncConflictDetected(
                UUID.randomUUID(),
                now,
                UUID.randomUUID(),
                UUID.randomUUID(),
                tripId,
                UUID.randomUUID(),
                "STOP_ARRIVED");
    }

    @Test
    void BR16_eventForCancelledStopCreatesSyncConflict() {
        var event = conflict(UUID.randomUUID());
        var itemId = UUID.randomUUID();
        when(processed.firstTime(any(), eq(event.eventId()))).thenReturn(true);
        when(ids.newId()).thenReturn(itemId);

        listener.on(event);

        verify(store).openSyncConflict(eq(itemId), eq(event), any(), eq(now));
        verify(events).publishEvent(any(AuditRecord.class));
    }

    @Test
    void BR16_workItemTitleNamesTheActionInVietnamese() {
        var event = conflict(UUID.randomUUID());
        when(processed.firstTime(any(), eq(event.eventId()))).thenReturn(true);
        when(ids.newId()).thenReturn(UUID.randomUUID());

        listener.on(event);

        verify(store)
                .openSyncConflict(
                        any(),
                        eq(event),
                        eq("Tài xế gửi thao tác \"Đã tới điểm\" cho chuyến đã đổi, cần kiểm tra"),
                        eq(now));
    }

    @Test
    void duplicateDeliveryCreatesOnlyOneWorkItem() {
        var event = conflict(UUID.randomUUID());
        when(processed.firstTime(any(), eq(event.eventId()))).thenReturn(false);

        listener.on(event);

        verify(store, never()).openSyncConflict(any(), any(), any(), any());
    }
}
