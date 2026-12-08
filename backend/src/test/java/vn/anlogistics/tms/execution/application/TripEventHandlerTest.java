package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverActionResult;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.domain.DriverEventBatchResult;
import vn.anlogistics.tms.settings.SettingsApi;

class TripEventHandlerTest {

    private final DispatchApi dispatch = mock(DispatchApi.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final TripEventHandler handler = new TripEventHandler(dispatch, settings);

    private final UUID company = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final UUID trip = UUID.randomUUID();
    private final Instant at = Instant.parse("2026-12-08T01:00:00Z");

    @Test
    void BR29_rejectRequiresReason() {
        var decision = handler.handle(context("TRIP_REJECTED", trip, Map.of()));

        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.REJECTED);
        assertThat(decision.rejectReason()).isEqualTo("REASON_REQUIRED");
        verifyNoInteractions(dispatch);
    }

    @Test
    void BR29_rejectRequiresNoteWhenReasonAsksForIt() {
        reasons();

        var decision = handler.handle(context("TRIP_REJECTED", trip, Map.of("reasonCode", "OTHER")));

        assertThat(decision.rejectReason()).isEqualTo("REASON_NOTE_REQUIRED");
    }

    @Test
    void BR29_rejectPassesReasonToDispatch() {
        reasons();
        when(dispatch.reject(company, user, trip, "OTHER", "Bận việc nhà", at)).thenReturn(DriverActionResult.APPLIED);

        var decision =
                handler.handle(context("TRIP_REJECTED", trip, Map.of("reasonCode", "OTHER", "note", "Bận việc nhà")));

        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.APPLIED);
    }

    @Test
    void BR16_conflictIsStored() {
        when(dispatch.accept(company, user, trip, at)).thenReturn(DriverActionResult.CONFLICT);

        var decision = handler.handle(context("TRIP_ACCEPTED", trip, Map.of()));

        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.CONFLICT);
        assertThat(decision.persistEvent()).isTrue();
    }

    @Test
    void nullOptionalPayloadFieldIsIgnored() {
        var payload = new java.util.HashMap<String, Object>();
        payload.put("reasonCode", "OTHER");
        payload.put("note", null);
        reasons();

        assertThat(handler.handle(context("TRIP_REJECTED", trip, payload)).rejectReason())
                .isEqualTo("REASON_NOTE_REQUIRED");
    }

    @Test
    void BR19_neverAssignedDriverIsRejected() {
        when(dispatch.markSeen(company, user, trip, at)).thenReturn(DriverActionResult.NOT_ASSIGNED);

        var decision = handler.handle(context("TRIP_SEEN", trip, Map.of()));

        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.REJECTED);
        assertThat(decision.persistEvent()).isFalse();
    }

    @Test
    void missingTripIdOrTripVersionIsRejected() {
        assertThat(handler.handle(context("TRIP_SEEN", null, Map.of())).rejectReason())
                .isEqualTo("TRIP_ID_REQUIRED");
        assertThat(handler.handle(context("CHANGE_ACKNOWLEDGED", trip, Map.of()))
                        .rejectReason())
                .isEqualTo("TRIP_VERSION_REQUIRED");
        verifyNoInteractions(dispatch);
    }

    private void reasons() {
        when(settings.listActiveReasonCodes(company))
                .thenReturn(List.of(new SettingsApi.ReasonCodeSummary(
                        UUID.randomUUID(), "REJECT", "OTHER", "Lý do khác", false, true, 99)));
    }

    private DriverEventContext context(String type, UUID tripId, Map<String, Object> payload) {
        var event = new DriverEventBatchEngine.IncomingEvent(
                UUID.randomUUID(), type, tripId, null, null, at, null, "1.0.0", payload);
        return new DriverEventContext(
                company, user, UUID.randomUUID(), at.plusSeconds(5), Optional.empty(), false, event, null);
    }
}
