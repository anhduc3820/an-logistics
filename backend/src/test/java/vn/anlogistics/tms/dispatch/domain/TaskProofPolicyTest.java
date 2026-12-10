package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TaskProofPolicyTest {

    @Test
    void BR12_blocksMissingPhotos() {
        var req = new ProofRequirements(2, false, false, false, false);
        assertThat(TaskProofPolicy.validate(req, 1, false, 0, null)).isEqualTo("PROOF_REQUIRED");
    }

    @Test
    void BR12_blocksMissingSignature() {
        var req = new ProofRequirements(1, true, false, false, false);
        assertThat(TaskProofPolicy.validate(req, 1, false, 0, null)).isEqualTo("PROOF_REQUIRED");
    }

    @Test
    void BR12_blocksMissingDocumentPhoto() {
        var req = new ProofRequirements(1, false, true, false, false);
        assertThat(TaskProofPolicy.validate(req, 1, false, 0, null)).isEqualTo("PROOF_REQUIRED");
    }

    @Test
    void BR12_blocksMissingRecipientName() {
        var req = new ProofRequirements(1, false, false, true, false);
        assertThat(TaskProofPolicy.validate(req, 1, false, 0, "   ")).isEqualTo("PROOF_REQUIRED");
        assertThat(TaskProofPolicy.validate(req, 1, false, 0, null)).isEqualTo("PROOF_REQUIRED");
    }

    @Test
    void BR12_allowsWhenAllCopiedRequirementsMet() {
        var req = new ProofRequirements(2, true, true, true, true);
        assertThat(TaskProofPolicy.validate(req, 2, true, 1, "Nguyễn Văn Nhận")).isNull();
        assertThat(TaskProofPolicy.validate(req, 3, true, 2, "Nguyễn Văn Nhận")).isNull();
    }

    @org.junit.jupiter.api.Test
    void BR18_backfillStillNeedsRecipientNameButNoPhotos() {
        var strict = new ProofRequirements(2, true, true, true, false);

        org.assertj.core.api.Assertions.assertThat(TaskProofPolicy.validateBackfill(strict, "Anh Tư"))
                .isNull();
        org.assertj.core.api.Assertions.assertThat(TaskProofPolicy.validateBackfill(strict, " "))
                .isEqualTo(TaskProofPolicy.ERROR_PROOF_REQUIRED);
    }
}
