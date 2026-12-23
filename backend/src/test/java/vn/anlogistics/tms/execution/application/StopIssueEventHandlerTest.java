package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverMilestoneOutcome;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTaskRequirements;
import vn.anlogistics.tms.dispatch.DispatchApi.IssueTarget;
import vn.anlogistics.tms.dispatch.DispatchApi.TaskResultInput;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.IncomingEvent;
import vn.anlogistics.tms.execution.domain.DriverEventBatchResult;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier.VerificationResult;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier.VerifiedProofObject;
import vn.anlogistics.tms.execution.infrastructure.ProofStore;
import vn.anlogistics.tms.execution.infrastructure.StopIssueStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.StopIssueReported;

class StopIssueEventHandlerTest {

    private static final UUID COMPANY_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000001");
    private static final UUID DRIVER_USER_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000002");
    private static final DispatchApi.Performer DRIVER = new DispatchApi.Performer.Driver(DRIVER_USER_ID);
    private static final UUID TRIP_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000010");
    private static final UUID STOP_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000020");
    private static final UUID TASK_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000030");
    private static final UUID ORDER_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000040");
    private static final Instant NOW = Instant.parse("2026-12-10T03:00:00Z");
    private static final String PHOTO = "proofs/1.jpg";

    private final DispatchApi dispatch = mock(DispatchApi.class);
    private final ProofObjectVerifier verifier = mock(ProofObjectVerifier.class);
    private final ProofStore proofStore = mock(ProofStore.class);
    private final StopIssueStore issueStore = mock(StopIssueStore.class);
    private final SettingsApi settings = mock(SettingsApi.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final IdGenerator ids = mock(IdGenerator.class);
    private StopIssueEventHandler handler;

    @BeforeEach
    void setUp() {
        handler = new StopIssueEventHandler(
                dispatch, settings, new ProofCollector(verifier, proofStore), issueStore, ids, events);
        when(ids.newId()).thenAnswer(i -> UUID.randomUUID());
        when(settings.listActiveReasonCodes(COMPANY_ID))
                .thenReturn(List.of(
                        reason("ISSUE", "OTHER", false, true),
                        reason("ISSUE", "COUNT_MISMATCH", true, false),
                        reason("FAILED", "WRONG_ADDRESS", false, false)));
        when(verifier.verify(COMPANY_ID, PHOTO, ProofKind.PHOTO))
                .thenReturn(new VerificationResult.Verified(
                        new VerifiedProofObject(UUID.randomUUID(), PHOTO, "sha", "image/jpeg", 10)));
        when(dispatch.closeTaskWithResult(any())).thenReturn(DriverMilestoneOutcome.applied(false, false));
    }

    private static SettingsApi.ReasonCodeSummary reason(String group, String code, boolean photo, boolean note) {
        return new SettingsApi.ReasonCodeSummary(UUID.randomUUID(), group, code, code, photo, note, 1);
    }

    private void target(String taskType, String status, DriverTaskRequirements requirements) {
        when(dispatch.findIssueTarget(COMPANY_ID, DRIVER, TRIP_ID, STOP_ID, TASK_ID))
                .thenReturn(Optional.of(new IssueTarget(ORDER_ID, taskType, status, requirements)));
    }

    private static DriverTaskRequirements none() {
        return new DriverTaskRequirements(0, false, false, false);
    }

    @Test
    void BR13_rejectsIssueTypeInvalidForPointType() {
        target("PICKUP", "PENDING", none());
        var decision = handler.handle(
                context("TASK_ISSUE_REPORTED", Map.of("issueType", "DAMAGED", "reasonCode", "OTHER", "note", "x")));
        assertThat(decision.rejectReason()).isEqualTo("ISSUE_TYPE_INVALID");
        verify(dispatch, never()).closeTaskWithResult(any());
    }

    @Test
    void BR13_requiresReasonOfIssueGroup() {
        target("DELIVERY", "PENDING", none());
        assertThat(handler.handle(context("TASK_ISSUE_REPORTED", Map.of("issueType", "SHORT")))
                        .rejectReason())
                .isEqualTo("REASON_REQUIRED");
        assertThat(handler.handle(context(
                                "TASK_ISSUE_REPORTED", Map.of("issueType", "SHORT", "reasonCode", "WRONG_ADDRESS")))
                        .rejectReason())
                .isEqualTo("REASON_INVALID");
        assertThat(handler.handle(context("TASK_ISSUE_REPORTED", Map.of("issueType", "SHORT", "reasonCode", "OTHER")))
                        .rejectReason())
                .isEqualTo("REASON_NOTE_REQUIRED");
        assertThat(handler.handle(context(
                                "TASK_ISSUE_REPORTED", Map.of("issueType", "SHORT", "reasonCode", "COUNT_MISMATCH")))
                        .rejectReason())
                .isEqualTo("PHOTO_REQUIRED");
    }

    @Test
    void BR12_blocksDeliveryIssueWithoutProof() {
        target("DELIVERY", "PENDING", new DriverTaskRequirements(1, true, false, true));
        var decision = handler.handle(context(
                "TASK_ISSUE_REPORTED",
                Map.of("issueType", "SHORT", "reasonCode", "COUNT_MISMATCH", "photoKeys", List.of(PHOTO))));
        assertThat(decision.rejectReason()).isEqualTo("PROOF_REQUIRED");
        verify(dispatch, never()).closeTaskWithResult(any());
    }

    @Test
    void BR13_closesTaskWithIssuesAndPublishesOnePerIssue() {
        target("DELIVERY", "PENDING", none());
        var decision = handler.handle(context(
                "TASK_ISSUE_REPORTED",
                Map.of(
                        "issueType",
                        "SHORT",
                        "reasonCode",
                        "COUNT_MISMATCH",
                        "photoKeys",
                        List.of(PHOTO),
                        "items",
                        List.of(Map.of("expectedQty", 5, "actualQty", 4)))));
        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        var input = ArgumentCaptor.forClass(TaskResultInput.class);
        verify(dispatch).closeTaskWithResult(input.capture());
        assertThat(input.getValue().status()).isEqualTo("DONE_WITH_ISSUES");

        java.util.Objects.requireNonNull(decision.afterEventPersisted()).run();
        verify(issueStore).insert(any(), any());
        var published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat((StopIssueReported) published.getValue()).satisfies(e -> {
            assertThat(e.issueType()).isEqualTo("SHORT");
            assertThat(e.orderId()).isEqualTo(ORDER_ID);
        });
    }

    /** Đ-63 (DEC-08): hàng chưa sẵn sàng là lấy hàng thất bại do khách, chỉ cần ảnh. */
    @Test
    void DEC08_notReadyFailsThePickupAndNeedsOnlyPhotos() {
        target("PICKUP", "PENDING", new DriverTaskRequirements(1, true, true, true));
        var payload = Map.<String, Object>of("issueType", "NOT_READY", "reasonCode", "OTHER", "note", "x");
        assertThat(handler.handle(context("TASK_ISSUE_REPORTED", payload)).rejectReason())
                .isEqualTo("PROOF_REQUIRED");

        var withPhoto = new java.util.HashMap<>(payload);
        withPhoto.put("photoKeys", List.of(PHOTO));
        var decision = handler.handle(context("TASK_ISSUE_REPORTED", withPhoto));

        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        var input = ArgumentCaptor.forClass(TaskResultInput.class);
        verify(dispatch).closeTaskWithResult(input.capture());
        assertThat(input.getValue().status()).isEqualTo("FAILED");
        assertThat(input.getValue().failureParty()).isEqualTo("CUSTOMER");
        java.util.Objects.requireNonNull(decision.afterEventPersisted()).run();
        verify(issueStore).insert(any(), any());
    }

    @Test
    void DEC08_notReadyOnAClosedPickupIsOnlyRecorded() {
        target("PICKUP", "DONE_WITH_ISSUES", none());
        handler.handle(
                context("TASK_ISSUE_REPORTED", Map.of("issueType", "NOT_READY", "reasonCode", "OTHER", "note", "x")));

        var input = ArgumentCaptor.forClass(TaskResultInput.class);
        verify(dispatch).closeTaskWithResult(input.capture());
        assertThat(input.getValue().status()).isEqualTo("DONE_WITH_ISSUES");
        assertThat(input.getValue().failureParty()).isNull();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"SHORT", "OVER", "WRONG_GOODS"})
    void DEC08_otherPickupIssuesStillCloseWithIssues(String issueType) {
        target("PICKUP", "PENDING", none());
        handler.handle(
                context("TASK_ISSUE_REPORTED", Map.of("issueType", issueType, "reasonCode", "OTHER", "note", "x")));

        var input = ArgumentCaptor.forClass(TaskResultInput.class);
        verify(dispatch).closeTaskWithResult(input.capture());
        assertThat(input.getValue().status()).isEqualTo("DONE_WITH_ISSUES");
    }

    @Test
    void BR06_failedDeliveryRequiresReasonAndPhoto() {
        target("DELIVERY", "PENDING", none());
        assertThat(handler.handle(context("TASK_FAILED", Map.of("photoKeys", List.of(PHOTO))))
                        .rejectReason())
                .isEqualTo("REASON_REQUIRED");
        assertThat(handler.handle(context(
                                "TASK_FAILED", Map.of("reasonCode", "WRONG_ADDRESS", "failureParty", "CUSTOMER")))
                        .rejectReason())
                .isEqualTo("PHOTO_REQUIRED");
        assertThat(handler.handle(context(
                                "TASK_FAILED", Map.of("reasonCode", "WRONG_ADDRESS", "photoKeys", List.of(PHOTO))))
                        .rejectReason())
                .isEqualTo("FAILURE_PARTY_REQUIRED");
        verify(dispatch, never()).closeTaskWithResult(any());
    }

    @Test
    void BR06_failedDeliveryKeepsFailurePartyAndNeedsNoSignature() {
        target("DELIVERY", "PENDING", new DriverTaskRequirements(2, true, true, true));
        var decision = handler.handle(context(
                "TASK_FAILED",
                Map.of("reasonCode", "WRONG_ADDRESS", "failureParty", "CUSTOMER", "photoKeys", List.of(PHOTO))));
        assertThat(decision.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        var input = ArgumentCaptor.forClass(TaskResultInput.class);
        verify(dispatch).closeTaskWithResult(input.capture());
        assertThat(input.getValue().status()).isEqualTo("FAILED");
        assertThat(input.getValue().failureParty()).isEqualTo("CUSTOMER");
        java.util.Objects.requireNonNull(decision.afterEventPersisted()).run();
        verify(issueStore, never()).insert(any(), any());
        verify(events).publishEvent(any(Object.class));
    }

    private static DriverEventContext context(String type, Map<String, Object> payload) {
        var event = new IncomingEvent(UUID.randomUUID(), type, TRIP_ID, STOP_ID, TASK_ID, NOW, null, "1.0.0", payload);
        return new DriverEventContext(
                COMPANY_ID, DRIVER_USER_ID, UUID.randomUUID(), NOW, Optional.empty(), false, event, null);
    }
}
