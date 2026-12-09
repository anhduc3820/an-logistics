package vn.anlogistics.tms.execution.application;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.dispatch.DispatchApi.CompletedProofInput;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.HandlerDecision;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier.VerifiedProofObject;
import vn.anlogistics.tms.execution.infrastructure.ProofStore;

/**
 * Xử lý sự kiện {@code TASK_COMPLETED} (P11-T03; DRV-05, BR-12, Đ-03, Đ-07, Đ-24, Đ-39): kiểm yêu cầu bằng chứng đã
 * chép vào việc tại điểm qua {@link DispatchApi}, xác thực từng ảnh/chữ ký trên S3, ghi {@code execution.proofs} và gọi
 * {@code dispatch} hoàn thành việc.
 */
@Component
class TaskCompletedEventHandler implements DriverEventHandler {

    private static final String FLAG_OUT_OF_ORDER = "out_of_order";

    private final DispatchApi dispatch;
    private final ProofObjectVerifier proofVerifier;
    private final ProofStore proofStore;

    TaskCompletedEventHandler(DispatchApi dispatch, ProofObjectVerifier proofVerifier, ProofStore proofStore) {
        this.dispatch = dispatch;
        this.proofVerifier = proofVerifier;
        this.proofStore = proofStore;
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

        List<String> photoKeys = parseStringList(ctx.event().payload().get("photoKeys"));
        if (photoKeys == null) {
            return HandlerDecision.rejected("PHOTO_KEYS_INVALID");
        }
        List<String> docPhotoKeys = parseStringList(ctx.event().payload().get("documentPhotoKeys"));
        if (docPhotoKeys == null) {
            return HandlerDecision.rejected("DOCUMENT_PHOTO_KEYS_INVALID");
        }
        String signatureKey = text(ctx, "signatureKey");
        String recipientName = text(ctx, "recipientName");
        boolean paperworkCollected = ctx.event().payload().get("paperworkCollected") instanceof Boolean b && b;
        Set<String> fallbackKeys = StopMilestoneEventHandler.fallbackKeys(ctx);

        var reqOpt = dispatch.findTaskRequirements(ctx.companyId(), ctx.driverUserId(), tripId, stopId, stopTaskId);
        if (reqOpt.isEmpty()) {
            return HandlerDecision.rejected("TRIP_NOT_ASSIGNED");
        }
        var req = reqOpt.get();
        if (photoKeys.size() < req.requiredPhotos()
                || (req.signatureRequired() && signatureKey == null)
                || (req.documentPhotoRequired() && docPhotoKeys.isEmpty())
                || (req.recipientNameRequired() && recipientName == null)) {
            return HandlerDecision.rejected("PROOF_REQUIRED");
        }

        List<PendingProof> verifiedProofs = new ArrayList<>();
        Set<UUID> seenProofIds = new HashSet<>();

        for (String key : photoKeys) {
            var res = verifyUnique(ctx.companyId(), key, ProofKind.PHOTO, seenProofIds);
            if (res instanceof VerifyStep.Invalid inv) {
                return HandlerDecision.rejected(inv.reasonCode());
            }
            verifiedProofs.add(
                    new PendingProof(((VerifyStep.Ok) res).object(), ProofKind.PHOTO, fallbackKeys.contains(key)));
        }
        if (signatureKey != null) {
            var res = verifyUnique(ctx.companyId(), signatureKey, ProofKind.SIGNATURE, seenProofIds);
            if (res instanceof VerifyStep.Invalid inv) {
                return HandlerDecision.rejected(inv.reasonCode());
            }
            verifiedProofs.add(new PendingProof(((VerifyStep.Ok) res).object(), ProofKind.SIGNATURE, false));
        }
        for (String key : docPhotoKeys) {
            var res = verifyUnique(ctx.companyId(), key, ProofKind.DOCUMENT_PHOTO, seenProofIds);
            if (res instanceof VerifyStep.Invalid inv) {
                return HandlerDecision.rejected(inv.reasonCode());
            }
            verifiedProofs.add(new PendingProof(
                    ((VerifyStep.Ok) res).object(), ProofKind.DOCUMENT_PHOTO, fallbackKeys.contains(key)));
        }

        List<CompletedProofInput> inputs = verifiedProofs.stream()
                .map(p -> new CompletedProofInput(
                        p.object().proofId(), p.kind().name(), p.object().s3Key()))
                .toList();

        var outcome = dispatch.completeTask(
                ctx.companyId(),
                ctx.driverUserId(),
                tripId,
                stopId,
                stopTaskId,
                recipientName,
                paperworkCollected,
                inputs,
                false,
                ctx.event().deviceTime());

        return switch (outcome.result()) {
            case NOT_ASSIGNED ->
                HandlerDecision.rejected(outcome.rejectReason() != null ? outcome.rejectReason() : "TRIP_NOT_ASSIGNED");
            case CONFLICT -> HandlerDecision.conflict(List.of());
            case APPLIED -> {
                Runnable saveProofs = () -> {
                    for (PendingProof p : verifiedProofs) {
                        proofStore.insert(new ProofStore.ProofRow(
                                p.object().proofId(),
                                ctx.companyId(),
                                ctx.event().eventId(),
                                stopTaskId,
                                p.kind(),
                                p.object().s3Key(),
                                p.object().sha256Hex(),
                                p.object().contentType(),
                                p.object().bytes(),
                                p.captureFallback(),
                                ctx.event().deviceTime(),
                                ctx.serverTime()));
                    }
                };
                yield outcome.outOfOrder()
                        ? HandlerDecision.appliedWithFlags(List.of(FLAG_OUT_OF_ORDER), saveProofs)
                        : HandlerDecision.appliedAfterPersist(saveProofs);
            }
        };
    }

    private record PendingProof(VerifiedProofObject object, ProofKind kind, boolean captureFallback) {}

    private sealed interface VerifyStep {
        record Ok(VerifiedProofObject object) implements VerifyStep {}

        record Invalid(String reasonCode) implements VerifyStep {}
    }

    private VerifyStep verifyUnique(UUID companyId, String key, ProofKind kind, Set<UUID> seenProofIds) {
        var verified = proofVerifier.verify(companyId, key, kind);
        if (verified instanceof ProofObjectVerifier.VerificationResult.Invalid inv) {
            return new VerifyStep.Invalid(inv.reasonCode());
        }
        var obj = ((ProofObjectVerifier.VerificationResult.Verified) verified).object();
        if (!seenProofIds.add(obj.proofId())) {
            return new VerifyStep.Invalid("DUPLICATE_PROOF_KEY");
        }
        return new VerifyStep.Ok(obj);
    }

    private static @Nullable List<String> parseStringList(@Nullable Object raw) {
        if (raw == null) {
            return List.of();
        }
        if (!(raw instanceof List<?> list)) {
            return null;
        }
        List<String> items = new ArrayList<>(list.size());
        for (Object item : list) {
            if (!(item instanceof String s) || s.isBlank()) {
                return null;
            }
            items.add(s.trim());
        }
        return items;
    }

    private static @Nullable String text(DriverEventContext ctx, String key) {
        return ctx.event().payload().get(key) instanceof String value && !value.isBlank() ? value.trim() : null;
    }
}
