package vn.anlogistics.tms.execution.application;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi.CompletedProofInput;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier.VerifiedProofObject;
import vn.anlogistics.tms.execution.infrastructure.ProofStore;

/** Đọc, xác thực trên S3 và ghi bằng chứng của một sự kiện kết thúc việc (BR-12, BR-06; Đ-03). */
@Component
class ProofCollector {

    private final ProofObjectVerifier verifier;
    private final ProofStore store;

    ProofCollector(ProofObjectVerifier verifier, ProofStore store) {
        this.verifier = verifier;
        this.store = store;
    }

    /** Khoá ảnh tài xế gửi, chưa xác thực. */
    record Keys(
            List<String> photoKeys,
            @Nullable String signatureKey,
            List<String> documentPhotoKeys,
            Set<String> fallbackKeys) {}

    record PendingProof(VerifiedProofObject object, ProofKind kind, boolean captureFallback) {}

    sealed interface KeysResult {
        record Parsed(Keys keys) implements KeysResult {}

        record Invalid(String reasonCode) implements KeysResult {}
    }

    sealed interface Result {
        record Verified(List<PendingProof> proofs) implements Result {
            List<CompletedProofInput> inputs() {
                return proofs.stream()
                        .map(p -> new CompletedProofInput(
                                p.object().proofId(),
                                p.kind().name(),
                                p.object().s3Key()))
                        .toList();
            }
        }

        record Invalid(String reasonCode) implements Result {}
    }

    static KeysResult keys(DriverEventContext ctx) {
        List<String> photoKeys = strings(ctx.event().payload().get("photoKeys"));
        if (photoKeys == null) {
            return new KeysResult.Invalid("PHOTO_KEYS_INVALID");
        }
        List<String> documentKeys = strings(ctx.event().payload().get("documentPhotoKeys"));
        if (documentKeys == null) {
            return new KeysResult.Invalid("DOCUMENT_PHOTO_KEYS_INVALID");
        }
        String signatureKey =
                ctx.event().payload().get("signatureKey") instanceof String s && !s.isBlank() ? s.trim() : null;
        return new KeysResult.Parsed(
                new Keys(photoKeys, signatureKey, documentKeys, StopMilestoneEventHandler.fallbackKeys(ctx)));
    }

    Result verify(UUID companyId, Keys keys) {
        List<PendingProof> proofs = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (String key : keys.photoKeys()) {
            boolean fallback = keys.fallbackKeys().contains(key);
            String error = add(proofs, seen, companyId, key, ProofKind.PHOTO, fallback);
            if (error != null) {
                return new Result.Invalid(error);
            }
        }
        String signatureKey = keys.signatureKey();
        if (signatureKey != null) {
            String error = add(proofs, seen, companyId, signatureKey, ProofKind.SIGNATURE, false);
            if (error != null) {
                return new Result.Invalid(error);
            }
        }
        for (String key : keys.documentPhotoKeys()) {
            boolean fallback = keys.fallbackKeys().contains(key);
            String error = add(proofs, seen, companyId, key, ProofKind.DOCUMENT_PHOTO, fallback);
            if (error != null) {
                return new Result.Invalid(error);
            }
        }
        return new Result.Verified(proofs);
    }

    /** Ghi sau khi {@code driver_events} đã có (khoá ngoại). */
    void save(DriverEventContext ctx, @Nullable UUID stopTaskId, List<PendingProof> proofs) {
        for (PendingProof p : proofs) {
            store.insert(new ProofStore.ProofRow(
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
    }

    private @Nullable String add(
            List<PendingProof> proofs,
            Set<UUID> seen,
            UUID companyId,
            String key,
            ProofKind kind,
            boolean captureFallback) {
        var result = verifier.verify(companyId, key, kind);
        if (result instanceof ProofObjectVerifier.VerificationResult.Invalid invalid) {
            return invalid.reasonCode();
        }
        var object = ((ProofObjectVerifier.VerificationResult.Verified) result).object();
        if (!seen.add(object.proofId())) {
            return "DUPLICATE_PROOF_KEY";
        }
        proofs.add(new PendingProof(object, kind, captureFallback));
        return null;
    }

    private static @Nullable List<String> strings(@Nullable Object raw) {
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
}
