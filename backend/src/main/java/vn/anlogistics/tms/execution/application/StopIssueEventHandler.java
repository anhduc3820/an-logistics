package vn.anlogistics.tms.execution.application;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTaskRequirements;
import vn.anlogistics.tms.dispatch.DispatchApi.IssueTarget;
import vn.anlogistics.tms.dispatch.DispatchApi.TaskResultInput;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.HandlerDecision;
import vn.anlogistics.tms.execution.domain.StopIssuePolicy;
import vn.anlogistics.tms.execution.infrastructure.StopIssueStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.execution.StopIssueReported;

/**
 * Xử lý {@code TASK_ISSUE_REPORTED} và {@code TASK_FAILED} (P13-T01; DRV-06, BR-06, BR-12, BR-13, Đ-12). Ngoại lệ trên
 * việc còn chờ phải đủ bằng chứng như hoàn thành việc (Đ-41); giao thất bại chỉ cần lý do và ảnh (BR-06).
 */
@Component
class StopIssueEventHandler implements DriverEventHandler {

    private static final String ISSUE = "TASK_ISSUE_REPORTED";
    private static final String FAILED = "TASK_FAILED";

    private final DispatchApi dispatch;
    private final SettingsApi settings;
    private final ProofCollector proofs;
    private final StopIssueStore issues;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;

    StopIssueEventHandler(
            DispatchApi dispatch,
            SettingsApi settings,
            ProofCollector proofs,
            StopIssueStore issues,
            IdGenerator ids,
            ApplicationEventPublisher events) {
        this.dispatch = dispatch;
        this.settings = settings;
        this.proofs = proofs;
        this.issues = issues;
        this.ids = ids;
        this.events = events;
    }

    /** Nội dung đã kiểm của một sự kiện; {@code issueType} là {@code null} khi giao thất bại. */
    private record Report(
            UUID tripId,
            UUID stopId,
            UUID stopTaskId,
            @Nullable String issueType,
            @Nullable String failureParty,
            String reasonCode,
            @Nullable String note,
            @Nullable String recipientName,
            List<StopIssuePolicy.Item> items) {}

    @Override
    public Set<String> supportedTypes() {
        return Set.of(ISSUE, FAILED);
    }

    @Override
    public HandlerDecision handle(DriverEventContext ctx) {
        UUID tripId = ctx.event().tripId();
        UUID stopId = ctx.event().stopId();
        UUID stopTaskId = ctx.event().stopTaskId();
        if (tripId == null) {
            return HandlerDecision.rejected("TRIP_ID_REQUIRED");
        }
        if (stopId == null) {
            return HandlerDecision.rejected("STOP_ID_REQUIRED");
        }
        if (stopTaskId == null) {
            return HandlerDecision.rejected("STOP_TASK_ID_REQUIRED");
        }
        boolean failed = FAILED.equals(ctx.event().type());

        var backfill = ctx.backfill();
        ProofCollector.Keys keys;
        if (backfill != null) {
            // nhập bù: ảnh chứng từ của lô thay ảnh hiện trường (Đ-42)
            var documents =
                    backfill.documents().stream().map(d -> d.object().s3Key()).toList();
            keys = new ProofCollector.Keys(documents, null, documents, Set.of());
        } else {
            var parsed = ProofCollector.keys(ctx);
            if (parsed instanceof ProofCollector.KeysResult.Invalid invalid) {
                return HandlerDecision.rejected(invalid.reasonCode());
            }
            keys = ((ProofCollector.KeysResult.Parsed) parsed).keys();
        }
        String note = text(ctx, "note");
        String reasonCode = text(ctx, "reasonCode");
        if (reasonCode == null) {
            return HandlerDecision.rejected("REASON_REQUIRED");
        }
        String reasonError = checkReason(ctx, failed ? "FAILED" : "ISSUE", reasonCode, note, keys.photoKeys());
        if (reasonError != null) {
            return HandlerDecision.rejected(reasonError);
        }

        String failureParty = null;
        if (failed) {
            if (keys.photoKeys().isEmpty()) {
                return HandlerDecision.rejected("PHOTO_REQUIRED"); // BR-06: luôn cần ảnh
            }
            failureParty = text(ctx, "failureParty");
            if (failureParty == null || !StopIssuePolicy.isValidFailureParty(failureParty)) {
                return HandlerDecision.rejected("FAILURE_PARTY_REQUIRED");
            }
        }

        var targetOpt = dispatch.findIssueTarget(ctx.companyId(), ctx.performer(), tripId, stopId, stopTaskId);
        if (targetOpt.isEmpty()) {
            return HandlerDecision.rejected("TRIP_NOT_ASSIGNED");
        }
        IssueTarget target = targetOpt.get();

        String issueType = null;
        boolean closeAsFailed = failed;
        List<StopIssuePolicy.Item> items = List.of();
        String recipientName = text(ctx, "recipientName");
        var pallets = PalletCounts.from(ctx);
        if (!failed) {
            issueType = text(ctx, "issueType");
            String taskType = target.taskType();
            // việc đã gỡ khỏi đơn không còn loại: để dispatch báo xung đột
            if (issueType == null
                    || !StopIssuePolicy.isKnownIssueType(issueType)
                    || (taskType != null && !StopIssuePolicy.isValidIssueType(issueType, taskType))) {
                return HandlerDecision.rejected("ISSUE_TYPE_INVALID");
            }
            var parsedItems = StopIssuePolicy.parseItems(ctx.event().payload().get("items"));
            if (parsedItems.isEmpty()) {
                return HandlerDecision.rejected("ITEMS_INVALID");
            }
            items = parsedItems.get();
            // việc đã đóng từ trước thì chỉ ghi nhận thêm ngoại lệ
            closeAsFailed = StopIssuePolicy.isFailedPickup(issueType) && "PENDING".equals(target.taskStatus());
            if (closeAsFailed) {
                failureParty = "CUSTOMER";
            }
            boolean complete;
            if (closeAsFailed) {
                // không có hàng để ký nhận: chỉ cần ảnh (Đ-41 mục 8, Đ-63)
                complete = backfill != null
                        || keys.photoKeys().size() >= target.requirements().requiredPhotos();
            } else {
                complete = backfill != null
                        ? !target.requirements().recipientNameRequired() || recipientName != null
                        : hasProof(target.requirements(), keys, recipientName);
            }
            if ("PENDING".equals(target.taskStatus()) && !complete) {
                return HandlerDecision.rejected("PROOF_REQUIRED");
            }
        }

        ProofCollector.Result.Verified verified;
        if (backfill != null) {
            verified = new ProofCollector.Result.Verified(backfill.documents());
        } else {
            var verification = proofs.verify(ctx.companyId(), keys);
            if (verification instanceof ProofCollector.Result.Invalid invalid) {
                return HandlerDecision.rejected(invalid.reasonCode());
            }
            verified = (ProofCollector.Result.Verified) verification;
        }

        var outcome = dispatch.closeTaskWithResult(new TaskResultInput(
                ctx.companyId(),
                ctx.performer(),
                tripId,
                stopId,
                stopTaskId,
                closeAsFailed ? "FAILED" : "DONE_WITH_ISSUES",
                failureParty,
                recipientName,
                pallets.delivered(),
                pallets.returned(),
                ctx.event().payload().get("paperworkCollected") instanceof Boolean b && b,
                verified.inputs(),
                ctx.event().deviceTime()));

        return switch (outcome.result()) {
            case NOT_ASSIGNED ->
                HandlerDecision.rejected(outcome.rejectReason() != null ? outcome.rejectReason() : "TRIP_NOT_ASSIGNED");
            case CONFLICT -> HandlerDecision.conflict(List.of());
            case APPLIED -> {
                var report = new Report(
                        tripId, stopId, stopTaskId, issueType, failureParty, reasonCode, note, recipientName, items);
                var own = backfill == null ? verified.proofs() : List.<ProofCollector.PendingProof>of();
                Runnable persist = () -> persist(ctx, report, target.orderId(), own);
                yield outcome.outOfOrder()
                        ? HandlerDecision.appliedWithFlags(List.of("out_of_order"), persist)
                        : HandlerDecision.appliedAfterPersist(persist);
            }
        };
    }

    /** Giao thất bại không phải StopIssue (Đ-12): chỉ ghi ảnh và phát sự kiện. */
    private void persist(
            DriverEventContext ctx, Report report, UUID orderId, List<ProofCollector.PendingProof> verified) {
        proofs.save(ctx, report.stopTaskId(), verified);
        String issueType = report.issueType();
        if (issueType != null) {
            issues.insert(
                    new StopIssueStore.Issue(
                            ids.newId(),
                            ctx.companyId(),
                            ctx.event().eventId(),
                            report.tripId(),
                            report.stopId(),
                            report.stopTaskId(),
                            orderId,
                            issueType,
                            report.reasonCode(),
                            report.note(),
                            ctx.serverTime()),
                    report.items().stream()
                            .map(i -> new StopIssueStore.Item(i.orderItemId(), i.expectedQty(), i.actualQty()))
                            .toList());
        }
        events.publishEvent(new StopIssueReported(
                ids.newId(),
                ctx.serverTime(),
                ctx.companyId(),
                ctx.driverUserId(),
                report.tripId(),
                report.stopId(),
                report.stopTaskId(),
                orderId,
                ctx.event().eventId(),
                issueType,
                report.reasonCode(),
                report.items().stream()
                        .map(i -> new StopIssueReported.Item(i.orderItemId(), i.expectedQty(), i.actualQty()))
                        .toList()));
    }

    private @Nullable String checkReason(
            DriverEventContext ctx, String group, String reasonCode, @Nullable String note, List<String> photoKeys) {
        var reason = settings.listActiveReasonCodes(ctx.companyId()).stream()
                .filter(r -> r.groupCode().equals(group) && r.code().equals(reasonCode))
                .findFirst();
        if (reason.isEmpty()) {
            return "REASON_INVALID";
        }
        if (reason.get().requiresNote() && note == null) {
            return "REASON_NOTE_REQUIRED";
        }
        if (reason.get().requiresPhoto() && photoKeys.isEmpty()) {
            return "PHOTO_REQUIRED";
        }
        return null;
    }

    private static boolean hasProof(
            DriverTaskRequirements required, ProofCollector.Keys keys, @Nullable String recipientName) {
        return keys.photoKeys().size() >= required.requiredPhotos()
                && (!required.signatureRequired() || keys.signatureKey() != null)
                && (!required.documentPhotoRequired()
                        || !keys.documentPhotoKeys().isEmpty())
                && (!required.recipientNameRequired() || recipientName != null);
    }

    private static @Nullable String text(DriverEventContext ctx, String key) {
        return ctx.event().payload().get(key) instanceof String value && !value.isBlank() ? value.trim() : null;
    }
}
