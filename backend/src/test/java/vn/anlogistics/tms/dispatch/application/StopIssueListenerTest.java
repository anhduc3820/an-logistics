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

    private static vn.anlogistics.tms.settings.SettingsApi settings() {
        var settings = mock(vn.anlogistics.tms.settings.SettingsApi.class);
        when(settings.get(any(), eq(vn.anlogistics.tms.settings.SettingKey.DISPATCH_RETURN_AUTO_ATTACH)))
                .thenReturn(false);
        return settings;
    }

    private final StopIssueListener listener = new StopIssueListener(
            processed,
            store,
            mock(ReturnCargo.class),
            settings(),
            new tools.jackson.databind.ObjectMapper(),
            ids,
            Clock.fixed(NOW, ZoneOffset.UTC),
            mock(ApplicationEventPublisher.class));

    @Test
    void BR13_createsWorkItemPerIssue() {
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        var first = issue("SHORT");
        var second = issue(null);

        listener.on(first);
        listener.on(second);

        verify(store).openStopIssue(any(), eq(first), any(), eq("Ngoại lệ tại điểm: Thiếu hàng"), eq(NOW));
        verify(store).openStopIssue(any(), eq(second), any(), eq("Việc tại điểm thất bại, cần xử lý"), eq(NOW));
    }

    @Test
    void BR13_redeliveredEventDoesNotCreateSecondWorkItem() {
        when(processed.firstTime(any(), any())).thenReturn(true, false);
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        var event = issue("SHORT");

        listener.on(event);
        listener.on(event);

        verify(store, times(1)).openStopIssue(any(), any(), any(), any(), any());
    }

    @Test
    void BR06_autoAttachWhenSettingEnabled() {
        var cargo = mock(ReturnCargo.class);
        var enabled = mock(vn.anlogistics.tms.settings.SettingsApi.class);
        when(enabled.get(any(), eq(vn.anlogistics.tms.settings.SettingKey.DISPATCH_RETURN_AUTO_ATTACH)))
                .thenReturn(true);
        var event = issue("SHORT");
        UUID itemId = UUID.randomUUID();
        UUID returnOrder = UUID.randomUUID();
        var item = new WorkItemStore.ReturnContext(
                itemId, event.tripId(), event.orderId(), event.stopTaskId(), "SHORT", null, "DriverEvent", null, null);
        var onBoard =
                new ReturnCargo.Cargo(event.orderId(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null);
        when(processed.firstTime(any(), any())).thenReturn(true);
        when(ids.newId()).thenReturn(itemId);
        when(store.findReturnContext(event.companyId(), itemId)).thenReturn(java.util.Optional.of(item));
        when(cargo.canAttach(event.companyId(), event.tripId())).thenReturn(true);
        when(cargo.cargoOf(event.companyId(), item)).thenReturn(java.util.Optional.of(onBoard));
        when(cargo.attach(event.companyId(), item, onBoard, null, null)).thenReturn(returnOrder);

        new StopIssueListener(
                        processed,
                        store,
                        cargo,
                        enabled,
                        new tools.jackson.databind.ObjectMapper(),
                        ids,
                        Clock.fixed(NOW, ZoneOffset.UTC),
                        mock(ApplicationEventPublisher.class))
                .on(event);

        verify(store).setReturnOrder(event.companyId(), itemId, returnOrder, NOW);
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
