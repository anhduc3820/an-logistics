package vn.anlogistics.tms.execution.infrastructure;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.execution.domain.DriverUploadKeyPolicy;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.shared.FileMagicValidator;
import vn.anlogistics.tms.shared.FileStorage;

/**
 * Kiểm tra tệp bằng chứng trên S3/RustFS trước khi tạo {@code Proof} (tab 5 § Ảnh và chữ ký; Đ-02, Đ-39): kiểm khoá
 * thuộc công ty, {@code HeadObject} tồn tại và ≤ 2 MB, đọc tệp kiểm magic bytes và tính SHA-256.
 */
@Component
public class ProofObjectVerifier {

    private final FileStorage storage;

    public ProofObjectVerifier(FileStorage storage) {
        this.storage = storage;
    }

    public record VerifiedProofObject(UUID proofId, String s3Key, String sha256Hex, String contentType, int bytes) {}

    public sealed interface VerificationResult {
        record Verified(VerifiedProofObject object) implements VerificationResult {}

        record Invalid(String reasonCode) implements VerificationResult {}
    }

    public VerificationResult verify(UUID companyId, String s3Key, ProofKind kind) {
        if (!DriverUploadKeyPolicy.isValidKeyForKind(companyId, s3Key, kind)) {
            return new VerificationResult.Invalid("INVALID_PROOF_KEY");
        }
        Optional<FileStorage.ObjectMetadata> head = storage.headObject(FileStorage.Bucket.PROOFS, s3Key);
        if (head.isEmpty()) {
            return new VerificationResult.Invalid("PROOF_NOT_UPLOADED");
        }
        long headLength = head.get().contentLength();
        if (headLength <= 0) {
            return new VerificationResult.Invalid("PROOF_EMPTY");
        }
        if (headLength > DriverUploadKeyPolicy.MAX_BYTES) {
            return new VerificationResult.Invalid("PROOF_TOO_LARGE");
        }
        byte[] content = storage.getObject(FileStorage.Bucket.PROOFS, s3Key);
        if (content.length <= 0) {
            return new VerificationResult.Invalid("PROOF_EMPTY");
        }
        if (content.length > DriverUploadKeyPolicy.MAX_BYTES) {
            return new VerificationResult.Invalid("PROOF_TOO_LARGE");
        }
        var detected = FileMagicValidator.detect(content);
        if (detected.isEmpty() || detected.get() != kind.expectedMediaType()) {
            return new VerificationResult.Invalid("PROOF_INVALID_TYPE");
        }
        byte[] digest = sha256(content);
        String expectedB64 = head.get().sha256Base64();
        if (expectedB64 != null && !expectedB64.isBlank()) {
            String actualB64 = Base64.getEncoder().encodeToString(digest);
            if (!expectedB64.equals(actualB64)) {
                return new VerificationResult.Invalid("PROOF_CHECKSUM_MISMATCH");
            }
        }
        UUID proofId = DriverUploadKeyPolicy.extractProofId(s3Key);
        String sha256Hex = HexFormat.of().formatHex(digest);
        return new VerificationResult.Verified(new VerifiedProofObject(
                proofId, s3Key, sha256Hex, kind.expectedMediaType().mimeType(), content.length));
    }

    private static byte[] sha256(byte[] content) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(content);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
