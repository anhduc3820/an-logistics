package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverMilestoneOutcome;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.IncomingEvent;
import vn.anlogistics.tms.execution.domain.DriverEventBatchResult;
import vn.anlogistics.tms.execution.domain.EventLocation;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier.VerificationResult;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier.VerifiedProofObject;
import vn.anlogistics.tms.execution.infrastructure.ProofStore;
import vn.anlogistics.tms.execution.infrastructure.ShiftStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;

class StopMilestoneEventHandlerTest {

    private static final UUID COMPANY_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000001");
    private static final UUID DRIVER_USER_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000002");
    private static final DispatchApi.Performer DRIVER = new DispatchApi.Performer.Driver(DRIVER_USER_ID);
    private static final UUID DEVICE_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000003");
    private static final UUID TRIP_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000010");
    private static final UUID STOP_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000020");
    private static final UUID PROOF_ID = UUID.fromString("0193a6d2-19f0-7c41-8a55-3e9d2f0b7a11");
    private static final Instant NOW = Instant.parse("2026-12-09T02:00:00Z");

    private DispatchApi dispatch;
    private SettingsApi settings;
    private ShiftStore shiftStore;
    private ProofObjectVerifier proofVerifier;
    private ProofStore proofStore;
    private StopMilestoneEventHandler handler;

    @BeforeEach
    void setUp() {
        dispatch = mock(DispatchApi.class);
        settings = mock(SettingsApi.class);
        shiftStore = mock(ShiftStore.class);
        proofVerifier = mock(ProofObjectVerifier.class);
        proofStore = mock(ProofStore.class);
        handler = new StopMilestoneEventHandler(dispatch, settings, shiftStore, proofVerifier, proofStore);
    }

    @Test
    void BR14_startRequiresOdometerAndPhoto() {
        var missingKm = context("TRIP_STARTED", null, Map.of("odometerPhotoKey", "proofs/x.jpg"), null);
        var res1 = handler.handle(missingKm);
        assertThat(res1.result()).isEqualTo(DriverEventBatchResult.REJECTED);
        assertThat(res1.rejectReason()).isEqualTo("ODOMETER_REQUIRED");

        var missingPhoto = context("TRIP_STARTED", null, Map.of("odometerKm", 12000.5), null);
        var res2 = handler.handle(missingPhoto);
        assertThat(res2.result()).isEqualTo(DriverEventBatchResult.REJECTED);
        assertThat(res2.rejectReason()).isEqualTo("ODOMETER_PHOTO_REQUIRED");
        verify(dispatch, never()).startTrip(any(), any(), any(), any(), any());
    }

    @Test
    void BR27_startTripOpensShiftLinksShiftTripAndSavesOdometerProof() {
        String key = "proofs/" + COMPANY_ID + "/2026/12/" + PROOF_ID + ".jpg";
        when(proofVerifier.verify(COMPANY_ID, key, ProofKind.ODOMETER_PHOTO))
                .thenReturn(new VerificationResult.Verified(
                        new VerifiedProofObject(PROOF_ID, key, "abc123", "image/jpeg", 15000)));
        when(dispatch.startTrip(eq(COMPANY_ID), eq(DRIVER), eq(TRIP_ID), eq(new BigDecimal("12500.5")), eq(NOW)))
                .thenReturn(DriverMilestoneOutcome.applied(false, false));
        UUID shiftId = UUID.randomUUID();
        when(shiftStore.ensureOpenShift(COMPANY_ID, DRIVER_USER_ID, NOW))
                .thenReturn(new ShiftStore.ShiftRow(shiftId, COMPANY_ID, DRIVER_USER_ID, NOW, NOW, null, null));

        var ctx = context(
                "TRIP_STARTED",
                null,
                Map.of("odometerKm", "12500.5", "odometerPhotoKey", key, "captureFallbackKeys", List.of(key)),
                null);
        var decision = handler.handle(ctx);

        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        assertThat(decision.afterEventPersisted()).isNotNull();
        decision.afterEventPersisted().run();

        verify(shiftStore).ensureOpenShift(COMPANY_ID, DRIVER_USER_ID, NOW);
        verify(shiftStore).linkTripToShift(shiftId, TRIP_ID, COMPANY_ID);
        verify(proofStore).insert(any(ProofStore.ProofRow.class));
    }

    @Test
    void BR10_arriveAddsGeofenceMismatchAndOutOfOrderFlags() {
        when(settings.get(COMPANY_ID, SettingKey.GEOFENCE_DEFAULT_RADIUS_M)).thenReturn(200);
        when(dispatch.arriveStop(COMPANY_ID, DRIVER, TRIP_ID, STOP_ID, 10.7, 106.7, 200, NOW))
                .thenReturn(DriverMilestoneOutcome.applied(true, true));

        var decision = handler.handle(context("STOP_ARRIVED", STOP_ID, Map.of(), new EventLocation(10.7, 106.7, 15)));

        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.APPLIED_WITH_FLAGS);
        assertThat(decision.flags()).containsExactly("geofence_mismatch", "out_of_order");
    }

    @Test
    void BR11_skipAndReorderValidateSkipGroupReasonCode() {
        when(settings.listActiveReasonCodes(COMPANY_ID))
                .thenReturn(List.of(new SettingsApi.ReasonCodeSummary(
                        UUID.randomUUID(), "SKIP", "GATE_CLOSED", "Cổng đóng", false, false, 1)));

        var badReason = handler.handle(context("STOP_SKIPPED", STOP_ID, Map.of("reasonCode", "WRONG"), null));
        assertThat(badReason.result()).isEqualTo(DriverEventBatchResult.REJECTED);
        assertThat(badReason.rejectReason()).isEqualTo("REASON_INVALID");

        when(dispatch.reorderStops(COMPANY_ID, DRIVER, TRIP_ID, List.of(STOP_ID), "GATE_CLOSED", null, NOW))
                .thenReturn(DriverMilestoneOutcome.applied(false, false));
        var okReorder = handler.handle(context(
                "STOPS_REORDERED",
                null,
                Map.of("stopIds", List.of(STOP_ID.toString()), "reasonCode", "GATE_CLOSED"),
                null));
        assertThat(okReorder.result()).isEqualTo(DriverEventBatchResult.APPLIED);
    }

    private static DriverEventContext context(
            String type, UUID stopId, Map<String, Object> payload, EventLocation loc) {
        var event = new IncomingEvent(UUID.randomUUID(), type, TRIP_ID, stopId, null, NOW, loc, "1.0.0", payload);
        return new DriverEventContext(COMPANY_ID, DRIVER_USER_ID, DEVICE_ID, NOW, Optional.empty(), true, event, loc);
    }
}
