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
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.ProcessedEventRegistry;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventReceived;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventResolved;

/** Việc cần xử lý của sự kiện không gửi được: mở một lần, đóng khi đã xử lý, dù hai tin tới sai thứ tự (Đ-62). */
class UndeliveredEventListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-23T02:00:00Z");

    private final UUID company = UUID.randomUUID();
    private final UUID trip = UUID.randomUUID();
    private final UUID undelivered = UUID.randomUUID();
    private final UUID driver = UUID.randomUUID();
    private final WorkItemStore store = mock(WorkItemStore.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final Set<String> processed = new HashSet<>();
    private final ProcessedEventRegistry registry = (listener, id) -> processed.add(listener + id);
    private final UndeliveredEventListener listener = new UndeliveredEventListener(
            registry, store, ids, Clock.fixed(NOW, ZoneOffset.UTC), mock(ApplicationEventPublisher.class));

    @BeforeEach
    void setUp() {
        when(ids.newId()).thenAnswer(call -> UUID.randomUUID());
    }

    @Test
    void opensOneDataAnomalyEvenWhenTheMessageIsRepeated() {
        var event = received("TASK_COMPLETED", NOW);

        listener.on(event);
        listener.on(event);

        verify(store)
                .openUndeliveredEvent(
                        any(),
                        eq(company),
                        eq("DATA_ANOMALY"),
                        eq("NORMAL"),
                        eq("Thao tác của tài xế chưa vào được hệ thống"),
                        eq(trip),
                        eq(undelivered),
                        eq(driver),
                        eq(NOW));
    }

    @Test
    void SOS_refusedSosIsCriticalAndShowsWhenItWasPressed() {
        listener.on(received("SOS_RAISED", Instant.parse("2026-12-22T18:05:00Z")));

        verifySos("Tài xế bấm SOS lúc 23/12/2026 01:05");
    }

    @Test
    void SOS_withoutTimeSaysSo() {
        listener.on(received("SOS_RAISED", null));

        verifySos("Tài xế bấm SOS, không rõ giờ bấm");
    }

    @Test
    void resolvedBeforeReceivedLeavesNoOpenItem() {
        listener.on(resolved("ENTERED", null, null));
        listener.on(received("STOP_ARRIVED", NOW));

        verify(store, never()).openUndeliveredEvent(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    /** EP-004-V19: dấu "đã xử lý" bị dọn sau 30 ngày nên lần đầu gặp cũng phải đóng. */
    @Test
    void resolvedAlwaysClosesTheItem() {
        listener.on(received("STOP_ARRIVED", NOW));
        listener.on(resolved("ENTERED", null, null));
        processed.clear();
        listener.on(resolved("ENTERED", null, null));

        verify(store, org.mockito.Mockito.times(2))
                .closeBySourceRef(
                        company,
                        "UndeliveredEvent",
                        undelivered,
                        "Ứng dụng tài xế đã gửi lại được thao tác này",
                        NOW,
                        null);
    }

    @Test
    void officeUserAndNoteAreKept() {
        UUID user = UUID.randomUUID();

        listener.on(resolved("ENTERED", null, user));
        verify(store).closeBySourceRef(company, "UndeliveredEvent", undelivered, "Đã nhập bù", NOW, user);
        listener.on(resolved("DISMISSED", "Trùng", user));
        verify(store).closeBySourceRef(company, "UndeliveredEvent", undelivered, "Trùng", NOW, user);
    }

    private void verifySos(String title) {
        verify(store)
                .openUndeliveredEvent(
                        any(),
                        eq(company),
                        eq("SOS"),
                        eq("CRITICAL"),
                        eq(title),
                        eq(trip),
                        eq(undelivered),
                        eq(driver),
                        eq(NOW));
    }

    private UndeliveredEventReceived received(String type, @Nullable Instant deviceTime) {
        return new UndeliveredEventReceived(
                UUID.randomUUID(), NOW, company, undelivered, driver, trip, type, deviceTime);
    }

    private UndeliveredEventResolved resolved(String resolution, @Nullable String note, @Nullable UUID officeUser) {
        return new UndeliveredEventResolved(UUID.randomUUID(), NOW, company, undelivered, resolution, note, officeUser);
    }
}
