package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.infrastructure.IncidentStore;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier;
import vn.anlogistics.tms.execution.infrastructure.ProofStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.IdGenerator;

class IncidentEventHandlerTest {

    private final IncidentStore incidents = mock(IncidentStore.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    private final IncidentEventHandler handler = new IncidentEventHandler(
            mock(DispatchApi.class),
            mock(SettingsApi.class),
            incidents,
            mock(ProofObjectVerifier.class),
            mock(ProofStore.class),
            mock(IdGenerator.class),
            events);

    @Test
    void INCIDENT_requiresShift() {
        var ctx = mock(DriverEventContext.class);
        when(ctx.inActiveShift()).thenReturn(false);

        var decision = handler.handle(ctx);

        assertThat(decision).isEqualTo(DriverEventBatchEngine.HandlerDecision.rejected("SHIFT_REQUIRED"));
        verifyNoInteractions(incidents, events);
    }
}
