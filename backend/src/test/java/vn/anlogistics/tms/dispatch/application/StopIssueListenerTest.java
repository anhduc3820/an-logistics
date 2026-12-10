package vn.anlogistics.tms.dispatch.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import vn.anlogistics.tms.shared.events.execution.StopIssueReported;

class StopIssueListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-10T03:00:00Z");

    private final ProcessedEventRegistry processed = mock(ProcessedEventRegistry.class);
    private final WorkItemStore store = mock(WorkItemStore.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final StopIssueListener listener = new StopIssueListener(
            processed, store, ids, Clock.fixed(NOW, ZoneOffset.UTC), mock(ApplicationEventPublisher.class));

    @Test
    void BR13_createsWorkItemPerIssue() {
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        var first = issue("SHORT");
        var second = issue(null);

        listener.on(first);
        listener.on(second);

        verify(store).openStopIssue(any(), eq(first), eq("Ngoại lệ tại điểm: SHORT"), eq(NOW));
        verify(store).openStopIssue(any(), eq(second), eq("Việc tại điểm thất bại, cần xử lý"), eq(NOW));
    }

    @Test
    void BR13_redeliveredEventDoesNotCreateSecondWorkItem() {
        when(processed.firstTime(any(), any())).thenReturn(true, false);
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        var event = issue("SHORT");

        listener.on(event);
        listener.on(event);

        verify(store, times(1)).openStopIssue(any(), any(), any(), any());
    }

    private static StopIssueReported issue(String issueType) {
        return new StopIssueReported(
                UUID.randomUUID(),
                NOW,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                issueType,
                "OTHER",
                java.util.List.of());
    }
}
