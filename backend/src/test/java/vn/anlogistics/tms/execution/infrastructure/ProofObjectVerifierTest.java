package vn.anlogistics.tms.execution.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.shared.FileStorage;

class ProofObjectVerifierTest {

    private static final UUID COMPANY_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000001");
    private static final UUID PROOF_ID = UUID.fromString("0193a6d2-19f0-7c41-8a55-3e9d2f0b7a11");
    private static final byte[] JPEG_SAMPLE = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
    private static final byte[] PNG_SAMPLE = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 9, 8};

    @Test
    void verifiesUploadedJpegAndComputesSha256() throws Exception {
        var storage = new InMemoryFileStorage();
        var verifier = new ProofObjectVerifier(storage);
        String key = "proofs/" + COMPANY_ID + "/2026/12/" + PROOF_ID + ".jpg";
        storage.putObject(FileStorage.Bucket.PROOFS, key, JPEG_SAMPLE, "image/jpeg");

        var outcome = verifier.verify(COMPANY_ID, key, ProofKind.PHOTO);

        assertThat(outcome).isInstanceOf(ProofObjectVerifier.VerificationResult.Verified.class);
        var verified = ((ProofObjectVerifier.VerificationResult.Verified) outcome).object();
        assertThat(verified.proofId()).isEqualTo(PROOF_ID);
        assertThat(verified.s3Key()).isEqualTo(key);
        assertThat(verified.contentType()).isEqualTo("image/jpeg");
        assertThat(verified.bytes()).isEqualTo(JPEG_SAMPLE.length);
        assertThat(verified.sha256Hex())
                .isEqualTo(HexFormat.of()
                        .formatHex(MessageDigest.getInstance("SHA-256").digest(JPEG_SAMPLE)));
    }

    @Test
    void rejectsMissingObjectSoDriverCanRetryUpload() {
        var storage = new InMemoryFileStorage();
        var verifier = new ProofObjectVerifier(storage);
        String key = "proofs/" + COMPANY_ID + "/2026/12/" + PROOF_ID + ".jpg";

        var outcome = verifier.verify(COMPANY_ID, key, ProofKind.PHOTO);

        assertThat(outcome).isEqualTo(new ProofObjectVerifier.VerificationResult.Invalid("PROOF_NOT_UPLOADED"));
    }

    @Test
    void rejectsWrongMagicBytesEvenWhenExtensionIsJpg() {
        var storage = new InMemoryFileStorage();
        var verifier = new ProofObjectVerifier(storage);
        String key = "proofs/" + COMPANY_ID + "/2026/12/" + PROOF_ID + ".jpg";
        storage.putObject(FileStorage.Bucket.PROOFS, key, PNG_SAMPLE, "image/jpeg");

        var outcome = verifier.verify(COMPANY_ID, key, ProofKind.PHOTO);

        assertThat(outcome).isEqualTo(new ProofObjectVerifier.VerificationResult.Invalid("PROOF_INVALID_TYPE"));
    }

    @Test
    void rejectsObjectLargerThanTwoMegabytes() {
        var storage = new InMemoryFileStorage();
        var verifier = new ProofObjectVerifier(storage);
        String key = "proofs/" + COMPANY_ID + "/2026/12/" + PROOF_ID + ".jpg";
        byte[] oversized = new byte[2 * 1024 * 1024 + 10];
        System.arraycopy(JPEG_SAMPLE, 0, oversized, 0, JPEG_SAMPLE.length);
        storage.putObject(FileStorage.Bucket.PROOFS, key, oversized, "image/jpeg");

        var outcome = verifier.verify(COMPANY_ID, key, ProofKind.PHOTO);

        assertThat(outcome).isEqualTo(new ProofObjectVerifier.VerificationResult.Invalid("PROOF_TOO_LARGE"));
    }

    private static final class InMemoryFileStorage implements FileStorage {
        private record Stored(byte[] bytes, String contentType) {}

        private final Map<String, Stored> files = new HashMap<>();

        @Override
        public PresignedUpload presignUpload(
                Bucket bucket, String key, String contentType, long contentLength, Duration ttl) {
            return new PresignedUpload(key, "mem://" + key, Map.of("Content-Type", contentType), Instant.EPOCH);
        }

        @Override
        public PresignedDownload presignDownload(Bucket bucket, String key, Duration ttl) {
            return new PresignedDownload(key, "mem://" + key, Instant.EPOCH);
        }

        @Override
        public void putObject(Bucket bucket, String key, byte[] content, String contentType) {
            files.put(bucket.name() + ":" + key, new Stored(content.clone(), contentType));
        }

        @Override
        public byte[] getObject(Bucket bucket, String key) {
            Stored stored = files.get(bucket.name() + ":" + key);
            if (stored == null) {
                throw new IllegalStateException("Missing object: " + key);
            }
            return stored.bytes().clone();
        }

        @Override
        public void deleteObject(Bucket bucket, String key) {
            files.remove(bucket.name() + ":" + key);
        }

        @Override
        public boolean exists(Bucket bucket, String key) {
            return files.containsKey(bucket.name() + ":" + key);
        }

        @Override
        public Optional<ObjectMetadata> headObject(Bucket bucket, String key) {
            Stored stored = files.get(bucket.name() + ":" + key);
            if (stored == null) {
                return Optional.empty();
            }
            return Optional.of(new ObjectMetadata(stored.bytes().length, stored.contentType(), null));
        }

        @Override
        public PresignedUpload presignUpload(
                Bucket bucket,
                String key,
                String contentType,
                long contentLength,
                @Nullable String sha256Base64,
                Duration ttl) {
            return presignUpload(bucket, key, contentType, contentLength, ttl);
        }
    }
}
