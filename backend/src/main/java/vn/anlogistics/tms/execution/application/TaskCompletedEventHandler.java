package vn.anlogistics.tms.execution.application;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.HandlerDecision;

/**
 * Xử lý sự kiện {@code TASK_COMPLETED} (P11-T03; DRV-05, BR-12, Đ-03, Đ-07, Đ-24, Đ-39): kiểm yêu cầu bằng chứng đã
 * chép vào việc tại điểm qua {@link DispatchApi}, xác thực từng ảnh/chữ ký trên S3, ghi {@code execution.proofs} và gọi
 * {@code dispatch} hoàn thành việc.
 */
@Component
class TaskCompletedEventHandler implements DriverEventHandler {

    private static final String FLAG_OUT_OF_ORDER = "out_of_order";

    private final DispatchApi dispatch;
    private final ProofCollector proofs;

    TaskCompletedEventHandler(DispatchApi dispatch, ProofCollector proofs) {
        this.dispatch = dispatch;
        this.proofs = proofs;
    }

    @Override
    public Set<String> supportedTypes() {
        return Set.of("TASK_COMPLETED");
    }

    @Override
    public HandlerDecision handle(DriverEventContext ctx) {
        UUID tripId = ctx.event().tripId();
        if (tripId == null) {
            return HandlerDecision.rejected("TRIP_ID_REQUIRED");
        }
        UUID stopId = ctx.event().stopId();
        if (stopId == null) {
            return HandlerDecision.rejected("STOP_ID_REQUIRED");
        }
        UUID stopTaskId = ctx.event().stopTaskId();
        if (stopTaskId == null) {
            return HandlerDecision.rejected("STOP_TASK_ID_REQUIRED");
        }

        String recipientName = text(ctx, "recipientName");
        var pallets = PalletCounts.from(ctx);
        boolean paperworkCollected = ctx.event().payload().get("paperworkCollected") instanceof Boolean b && b;

        var reqOpt = dispatch.findTaskRequirements(ctx.companyId(), ctx.performer(), tripId, stopId, stopTaskId);
        if (reqOpt.isEmpty()) {
            return HandlerDecision.rejected("TRIP_NOT_ASSIGNED");
        }
        var req = reqOpt.get();
        var backfill = ctx.backfill();
        ProofCollector.Result.Verified verified;
        if (backfill != null) {
            // nhập bù: ảnh chứng từ của lô là bằng chứng, người gọi ghi sau khi lưu sự kiện (Đ-42)
            if (req.recipientNameRequired() && recipientName == null) {
                return HandlerDecision.rejected("PROOF_REQUIRED");
            }
            verified = new ProofCollector.Result.Verified(backfill.documents());
        } else {
            var parsed = ProofCollector.keys(ctx);
            if (parsed instanceof ProofCollector.KeysResult.Invalid invalid) {
                return HandlerDecision.rejected(invalid.reasonCode());
            }
            var keys = ((ProofCollector.KeysResult.Parsed) parsed).keys();
            if (keys.photoKeys().size() < req.requiredPhotos()
                    || (req.signatureRequired() && keys.signatureKey() == null)
                    || (req.documentPhotoRequired() && keys.documentPhotoKeys().isEmpty())
                    || (req.recipientNameRequired() && recipientName == null)) {
                return HandlerDecision.rejected("PROOF_REQUIRED");
            }
            var verification = proofs.verify(ctx.companyId(), keys);
            if (verification instanceof ProofCollector.Result.Invalid invalid) {
                return HandlerDecision.rejected(invalid.reasonCode());
            }
            verified = (ProofCollector.Result.Verified) verification;
        }

        var outcome = dispatch.completeTask(
                ctx.companyId(),
                ctx.performer(),
                tripId,
                stopId,
                stopTaskId,
                recipientName,
                pallets.delivered(),
                pallets.returned(),
                paperworkCollected,
                verified.inputs(),
                ctx.event().deviceTime());

        return switch (outcome.result()) {
            case NOT_ASSIGNED ->
                HandlerDecision.rejected(outcome.rejectReason() != null ? outcome.rejectReason() : "TRIP_NOT_ASSIGNED");
            case CONFLICT -> HandlerDecision.conflict(List.of());
            case APPLIED -> {
                var own = backfill == null ? verified.proofs() : List.<ProofCollector.PendingProof>of();
                Runnable saveProofs = () -> proofs.save(ctx, stopTaskId, own);
                yield outcome.outOfOrder()
                        ? HandlerDecision.appliedWithFlags(List.of(FLAG_OUT_OF_ORDER), saveProofs)
                        : HandlerDecision.appliedAfterPersist(saveProofs);
            }
        };
    }

    private static @Nullable String text(DriverEventContext ctx, String key) {
        return ctx.event().payload().get(key) instanceof String value && !value.isBlank() ? value.trim() : null;
    }
}
