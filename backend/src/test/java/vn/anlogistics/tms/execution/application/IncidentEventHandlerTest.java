package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.domain.DriverEventBatchResult;
import vn.anlogistics.tms.execution.domain.EventLocation;
import vn.anlogistics.tms.execution.infrastructure.IncidentStore;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier;
import vn.anlogistics.tms.execution.infrastructure.ProofStore;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.SosRaised;

class IncidentEventHandlerTest {

    private static final Instant NOW = Instant.parse("2026-12-24T01:00:00Z");
    private static final Instant PRESSED = NOW.minusSeconds(60);

    private final UUID company = UUID.randomUUID();
    private final UUID driver = UUID.randomUUID();
    private final DispatchApi dispatch = mock(DispatchApi.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private final IncidentStore incidents = mock(IncidentStore.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    private final IncidentEventHandler handler = new IncidentEventHandler(
            dispatch,
            mock(SettingsApi.class),
            incidents,
            mock(ProofObjectVerifier.class),
            mock(ProofStore.class),
            ids,
            events);

    @BeforeEach
    void setUp() {
        when(ids.newId()).thenAnswer(call -> UUID.randomUUID());
        when(dispatch.incidentVehicleOf(company, driver)).thenReturn(Optional.empty());
    }

    @Test
    void INCIDENT_requiresShift() {
        var outcome = process("INCIDENT_REPORTED", Optional.empty());

        assertThat(outcome.result()).isEqualTo(DriverEventBatchResult.REJECTED);
        assertThat(outcome.rejectReason()).isEqualTo("SHIFT_REQUIRED");
        verifyNoInteractions(incidents, events);
    }

    @Test
    void SOS_outsideShiftIsAppliedWithFlag() {
        var outcome = process("SOS_RAISED", Optional.empty());

        assertThat(outcome.result()).isEqualTo(DriverEventBatchResult.APPLIED_WITH_FLAGS);
        assertThat(outcome.flags()).containsExactly("outside_shift");
        var sos = published();
        assertThat(sos.driverUserId()).isEqualTo(driver);
        assertThat(sos.outsideShift()).isTrue();
        assertThat(sos.pressedAt()).isEqualTo(PRESSED);
    }

    @Test
    void SOS_inShiftHasNoFlagAndKeepsLocation() {
        var outcome = process("SOS_RAISED", Optional.of(mock(ShiftStore.ShiftRow.class)));

        assertThat(outcome.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        assertThat(outcome.flags()).isEmpty();
        assertThat(published().outsideShift()).isFalse();
        assertThat(stored().lat()).isEqualTo(10.9);
    }

    @Test
    void BR28_sosOutsideShiftStoresNoLocation() {
        var outcome = process("SOS_RAISED", Optional.empty());

        assertThat(outcome.acceptedLocation()).isNull();
        assertThat(stored().lat()).isNull();
        assertThat(stored().lon()).isNull();
    }

    /** TC-114-I1 (phần đơn vị): bản gửi trùng cùng lúc, bị bảng sự kiện từ chối, không báo động lần nữa. */
    @Test
    void SOS_refusedByTheEventTablePublishesNothing() {
        var outcome = process("SOS_RAISED", Optional.empty(), false);

        assertThat(outcome.result()).isEqualTo(DriverEventBatchResult.DUPLICATE);
        verifyNoInteractions(incidents, events);
    }

    private DriverEventBatchEngine.EventOutcome process(String type, Optional<ShiftStore.ShiftRow> shift) {
        return process(type, shift, true);
    }

    /** Đi qua bộ xử lý lô thật, vì BR-28 bỏ toạ độ ở đó, trước handler. Điện thoại luôn gửi toạ độ, đồng ý còn hiệu lực. */
    private DriverEventBatchEngine.EventOutcome process(
            String type, Optional<ShiftStore.ShiftRow> shift, boolean inserted) {
        var incoming = new DriverEventBatchEngine.IncomingEvent(
                UUID.randomUUID(),
                type,
                null,
                null,
                null,
                PRESSED,
                new EventLocation(10.9, 106.7, 5),
                "1.0.0",
                Map.of());
        var store = mock(DriverEventBatchEngine.EventStorePort.class);
        when(store.insertIfAbsent(any(), any(), any(), any())).thenReturn(inserted);
        return DriverEventBatchEngine.processSingle(
                incoming,
                NOW,
                10,
                shift.isPresent(),
                true,
                store,
                (event, location) -> handler.handle(
                        new DriverEventContext(company, driver, UUID.randomUUID(), NOW, shift, true, event, location)));
    }

    private SosRaised published() {
        var captor = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(captor.capture());
        return (SosRaised) captor.getValue();
    }

    private IncidentStore.Row stored() {
        var captor = ArgumentCaptor.forClass(IncidentStore.Row.class);
        verify(incidents).insert(captor.capture());
        return captor.getValue();
    }
}
