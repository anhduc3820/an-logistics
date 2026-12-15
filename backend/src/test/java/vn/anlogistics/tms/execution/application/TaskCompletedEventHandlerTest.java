package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverMilestoneOutcome;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTaskRequirements;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.IncomingEvent;
import vn.anlogistics.tms.execution.domain.DriverEventBatchResult;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier.VerificationResult;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier.VerifiedProofObject;
import vn.anlogistics.tms.execution.infrastructure.ProofStore;

class TaskCompletedEventHandlerTest {

    private static final UUID COMPANY_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000001");
    private static final UUID DRIVER_USER_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000002");
    private static final DispatchApi.Performer DRIVER = new DispatchApi.Performer.Driver(DRIVER_USER_ID);
    private static final UUID DEVICE_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000003");
    private static final UUID TRIP_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000010");
    private static final UUID STOP_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000020");
    private static final UUID TASK_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000030");
    private static final Instant NOW = Instant.parse("2026-12-09T03:00:00Z");

    private DispatchApi dispatch;
    private ProofObjectVerifier proofVerifier;
    private ProofStore proofStore;
    private TaskCompletedEventHandler handler;

    @BeforeEach
    void setUp() {
        dispatch = mock(DispatchApi.class);
        proofVerifier = mock(ProofObjectVerifier.class);
        proofStore = mock(ProofStore.class);
        handler = new TaskCompletedEventHandler(dispatch, new ProofCollector(proofVerifier, proofStore));
    }

    @Test
    void BR12_blocksMissingPhotos() {
        when(dispatch.findTaskRequirements(COMPANY_ID, DRIVER, TRIP_ID, STOP_ID, TASK_ID))
                .thenReturn(Optional.of(new DriverTaskRequirements(2, false, false, false)));

        var decision = handler.handle(context(Map.of("photoKeys", List.of("proofs/1.jpg"))));
        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.REJECTED);
        assertThat(decision.rejectReason()).isEqualTo("PROOF_REQUIRED");
        verify(proofVerifier, never()).verify(any(), any(), any());
    }

    @Test
    void BR12_blocksMissingSignature() {
        when(dispatch.findTaskRequirements(COMPANY_ID, DRIVER, TRIP_ID, STOP_ID, TASK_ID))
                .thenReturn(Optional.of(new DriverTaskRequirements(1, true, false, false)));

        var decision = handler.handle(context(Map.of("photoKeys", List.of("proofs/1.jpg"))));
        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.REJECTED);
        assertThat(decision.rejectReason()).isEqualTo("PROOF_REQUIRED");
    }

    @Test
    void BR12_blocksMissingRecipientName() {
        when(dispatch.findTaskRequirements(COMPANY_ID, DRIVER, TRIP_ID, STOP_ID, TASK_ID))
                .thenReturn(Optional.of(new DriverTaskRequirements(1, false, false, true)));

        var decision = handler.handle(context(Map.of("photoKeys", List.of("proofs/1.jpg"), "recipientName", " ")));
        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.REJECTED);
        assertThat(decision.rejectReason()).isEqualTo("PROOF_REQUIRED");
    }

    @Test
    void BR12_verifiesProofsOnS3AndPersistsWithCaptureFallbackFlag() {
        UUID p1 = UUID.randomUUID();
        UUID sig = UUID.randomUUID();
        String photoKey = "proofs/" + COMPANY_ID + "/2026/12/" + p1 + ".jpg";
        String sigKey = "proofs/" + COMPANY_ID + "/2026/12/" + sig + ".png";

        when(dispatch.findTaskRequirements(COMPANY_ID, DRIVER, TRIP_ID, STOP_ID, TASK_ID))
                .thenReturn(Optional.of(new DriverTaskRequirements(1, true, false, true)));
        when(proofVerifier.verify(COMPANY_ID, photoKey, ProofKind.PHOTO))
                .thenReturn(new VerificationResult.Verified(
                        new VerifiedProofObject(p1, photoKey, "sha-photo", "image/jpeg", 20000)));
        when(proofVerifier.verify(COMPANY_ID, sigKey, ProofKind.SIGNATURE))
                .thenReturn(new VerificationResult.Verified(
                        new VerifiedProofObject(sig, sigKey, "sha-sig", "image/png", 5000)));
        when(dispatch.completeTask(
                        eq(COMPANY_ID),
                        eq(DRIVER),
                        eq(TRIP_ID),
                        eq(STOP_ID),
                        eq(TASK_ID),
                        eq("Nguyễn Văn Nhận"),
                        any(),
                        any(),
                        eq(true),
                        any(),
                        eq(NOW)))
                .thenReturn(DriverMilestoneOutcome.applied(false, false));

        var decision = handler.handle(context(Map.of(
                "recipientName",
                "Nguyễn Văn Nhận",
                "photoKeys",
                List.of(photoKey),
                "signatureKey",
                sigKey,
                "paperworkCollected",
                true,
                "captureFallbackKeys",
                List.of(photoKey))));

        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        assertThat(decision.afterEventPersisted()).isNotNull();
        decision.afterEventPersisted().run();
        verify(proofStore, times(2)).insert(any(ProofStore.ProofRow.class));
    }

    @Test
    void BR33_forwardsPalletCountsToDispatch() {
        when(dispatch.findTaskRequirements(COMPANY_ID, DRIVER, TRIP_ID, STOP_ID, TASK_ID))
                .thenReturn(Optional.of(new DriverTaskRequirements(0, false, false, false)));
        when(dispatch.completeTask(
                        eq(COMPANY_ID),
                        eq(DRIVER),
                        eq(TRIP_ID),
                        eq(STOP_ID),
                        eq(TASK_ID),
                        any(),
                        eq(12),
                        eq(0),
                        eq(false),
                        any(),
                        eq(NOW)))
                .thenReturn(DriverMilestoneOutcome.applied(false, false));

        var decision = handler.handle(context(Map.of("palletsDelivered", 12, "palletsReturned", 0)));

        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.APPLIED);
    }

    @Test
    void BR33_dispatchRejectionBecomesProofRequired() {
        when(dispatch.findTaskRequirements(COMPANY_ID, DRIVER, TRIP_ID, STOP_ID, TASK_ID))
                .thenReturn(Optional.of(new DriverTaskRequirements(0, false, false, false)));
        when(dispatch.completeTask(any(), any(), any(), any(), any(), any(), any(), any(), eq(false), any(), any()))
                .thenReturn(DriverMilestoneOutcome.rejected("PROOF_REQUIRED"));

        var decision = handler.handle(context(Map.of()));

        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.REJECTED);
    }

    private static DriverEventContext context(Map<String, Object> payload) {
        var event = new IncomingEvent(
                UUID.randomUUID(), "TASK_COMPLETED", TRIP_ID, STOP_ID, TASK_ID, NOW, null, "1.0.0", payload);
        return new DriverEventContext(COMPANY_ID, DRIVER_USER_ID, DEVICE_ID, NOW, Optional.empty(), true, event, null);
    }
}
