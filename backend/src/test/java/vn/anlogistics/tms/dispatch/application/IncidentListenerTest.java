package vn.anlogistics.tms.dispatch.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.SosRaised;

/** Tiêu đề việc SOS: giờ bấm, và có ca đang mở hay không (Đ-60 DEC-03). */
class IncidentListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-24T02:00:00Z");
    private static final Instant PRESSED = Instant.parse("2026-12-23T18:05:00Z");

    private final UUID company = UUID.randomUUID();
    private final UUID driver = UUID.randomUUID();
    private final UUID incident = UUID.randomUUID();
    private final WorkItemStore store = mock(WorkItemStore.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final IncidentListener listener = new IncidentListener(
            (name, id) -> true, store, ids, Clock.fixed(NOW, ZoneOffset.UTC), mock(ApplicationEventPublisher.class));

    @Test
    void SOS_inShiftShowsWhenItWasPressed() {
        verifyTitle(false, PRESSED, "Tài xế bấm SOS lúc 24/12/2026 01:05");
    }

    @Test
    void SOS_outsideShiftSaysThatNoShiftIsOpen() {
        verifyTitle(true, PRESSED, "Tài xế bấm SOS lúc 24/12/2026 01:05 (hệ thống không có ca đang mở)");
    }

    @Test
    void SOS_fromThePreviousVersionHasNeither() {
        verifyTitle(null, null, "Tài xế bấm SOS, không rõ giờ bấm");
    }

    private void verifyTitle(@Nullable Boolean outsideShift, @Nullable Instant pressedAt, String title) {
        when(ids.newId()).thenReturn(UUID.randomUUID());

        listener.on(new SosRaised(
                UUID.randomUUID(), NOW, company, driver, null, incident, UUID.randomUUID(), outsideShift, pressedAt));

        verify(store)
                .openIncident(
                        any(),
                        eq(company),
                        eq("SOS"),
                        eq("CRITICAL"),
                        eq(title),
                        eq(null),
                        eq(incident),
                        eq(driver),
                        eq(NOW));
    }
}
