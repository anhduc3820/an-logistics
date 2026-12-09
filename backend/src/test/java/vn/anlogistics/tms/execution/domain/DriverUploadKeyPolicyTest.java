package vn.anlogistics.tms.execution.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;

class DriverUploadKeyPolicyTest {

    private static final UUID COMPANY_ID = UUID.fromString("0193a6d0-0000-7000-8000-000000000001");
    private static final UUID PROOF_ID = UUID.fromString("0193a6d2-19f0-7c41-8a55-3e9d2f0b7a11");
    private static final String VALID_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";

    @Test
    void acceptsValidJpegProofUploadAndConvertsSha256ToBase64() {
        String key = "proofs/" + COMPANY_ID + "/2026/12/" + PROOF_ID + ".jpg";
        var validated =
                DriverUploadKeyPolicy.validateUploadRequest(COMPANY_ID, key, "image/jpeg", 350_000, VALID_SHA256);

        assertThat(validated.key()).isEqualTo(key);
        assertThat(validated.contentType()).isEqualTo("image/jpeg");
        assertThat(validated.contentLength()).isEqualTo(350_000L);
        assertThat(validated.sha256Hex()).isEqualTo(VALID_SHA256);
        assertThat(validated.sha256Base64())
                .isEqualTo(java.util.Base64.getEncoder()
                        .encodeToString(HexFormat.of().parseHex(VALID_SHA256)));
    }

    @Test
    void acceptsValidPngSignatureUpload() {
        String key = "proofs/" + COMPANY_ID + "/2026/01/" + PROOF_ID + ".png";
        var validated = DriverUploadKeyPolicy.validateUploadRequest(COMPANY_ID, key, "image/png", 42_000, VALID_SHA256);

        assertThat(validated.key()).isEqualTo(key);
        assertThat(validated.contentType()).isEqualTo("image/png");
    }

    @Test
    void rejectsKeyFromAnotherCompanyOrTraversal() {
        UUID otherCompany = UUID.fromString("0193a6d0-0000-7000-8000-000000000099");
        String foreignKey = "proofs/" + otherCompany + "/2026/12/" + PROOF_ID + ".jpg";

        assertThatThrownBy(() -> DriverUploadKeyPolicy.validateUploadRequest(
                        COMPANY_ID, foreignKey, "image/jpeg", 1024, VALID_SHA256))
                .isInstanceOf(BusinessRuleViolation.class);

        String traversalKey = "proofs/" + COMPANY_ID + "/2026/12/../" + PROOF_ID + ".jpg";
        assertThatThrownBy(() -> DriverUploadKeyPolicy.validateUploadRequest(
                        COMPANY_ID, traversalKey, "image/jpeg", 1024, VALID_SHA256))
                .isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void rejectsExtensionContentTypeMismatch() {
        String jpgKey = "proofs/" + COMPANY_ID + "/2026/12/" + PROOF_ID + ".jpg";
        assertThatThrownBy(() -> DriverUploadKeyPolicy.validateUploadRequest(
                        COMPANY_ID, jpgKey, "image/png", 1024, VALID_SHA256))
                .isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void rejectsOversizedOrEmptyUpload() {
        String key = "proofs/" + COMPANY_ID + "/2026/12/" + PROOF_ID + ".jpg";
        assertThatThrownBy(() -> DriverUploadKeyPolicy.validateUploadRequest(
                        COMPANY_ID, key, "image/jpeg", DriverUploadKeyPolicy.MAX_BYTES + 1, VALID_SHA256))
                .isInstanceOf(BusinessRuleViolation.class);

        assertThatThrownBy(() ->
                        DriverUploadKeyPolicy.validateUploadRequest(COMPANY_ID, key, "image/jpeg", 0, VALID_SHA256))
                .isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void rejectsMalformedSha256() {
        String key = "proofs/" + COMPANY_ID + "/2026/12/" + PROOF_ID + ".jpg";
        assertThatThrownBy(() ->
                        DriverUploadKeyPolicy.validateUploadRequest(COMPANY_ID, key, "image/jpeg", 1024, "not-a-hash"))
                .isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void matchesProofKindToExpectedExtension() {
        String jpgKey = "proofs/" + COMPANY_ID + "/2026/12/" + PROOF_ID + ".jpg";
        String pngKey = "proofs/" + COMPANY_ID + "/2026/12/" + PROOF_ID + ".png";

        assertThat(DriverUploadKeyPolicy.isValidKeyForKind(COMPANY_ID, jpgKey, ProofKind.PHOTO))
                .isTrue();
        assertThat(DriverUploadKeyPolicy.isValidKeyForKind(COMPANY_ID, jpgKey, ProofKind.DOCUMENT_PHOTO))
                .isTrue();
        assertThat(DriverUploadKeyPolicy.isValidKeyForKind(COMPANY_ID, jpgKey, ProofKind.ODOMETER_PHOTO))
                .isTrue();
        assertThat(DriverUploadKeyPolicy.isValidKeyForKind(COMPANY_ID, pngKey, ProofKind.SIGNATURE))
                .isTrue();
        assertThat(DriverUploadKeyPolicy.isValidKeyForKind(COMPANY_ID, pngKey, ProofKind.PHOTO))
                .isFalse();
        assertThat(DriverUploadKeyPolicy.isValidKeyForKind(COMPANY_ID, jpgKey, ProofKind.SIGNATURE))
                .isFalse();
    }
}
