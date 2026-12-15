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

    private static final ProofRequirements PALLET = new ProofRequirements(0, false, false, false, false, true);

    @Test
    void BR33_blocksDeliveryWithoutPalletCounts() {
        assertThat(TaskProofPolicy.validatePallets(PALLET, null, null)).isEqualTo("PROOF_REQUIRED");
        assertThat(TaskProofPolicy.validatePallets(PALLET, 10, null)).isEqualTo("PROOF_REQUIRED");
        assertThat(TaskProofPolicy.validatePallets(PALLET, null, 3)).isEqualTo("PROOF_REQUIRED");
    }

    @Test
    void BR33_allowsZeroReturned() {
        assertThat(TaskProofPolicy.validatePallets(PALLET, 10, 0)).isNull();
    }

    @Test
    void BR33_rejectsNegativeCounts() {
        assertThat(TaskProofPolicy.validatePallets(PALLET, -1, 0)).isEqualTo("PROOF_REQUIRED");
        assertThat(TaskProofPolicy.validatePallets(PALLET, 10, -1)).isEqualTo("PROOF_REQUIRED");
    }

    @Test
    void BR33_notRequiredWhenFlagOff() {
        assertThat(TaskProofPolicy.validatePallets(ProofRequirements.NONE, null, null))
                .isNull();
    }

    @Test
    void BR33_flagAppliesToDeliveryOnly() {
        assertThat(ProofRequirements.of(true, 1, 2, true, true, true, true, true)
                        .palletReturnRequired())
                .isFalse();
        assertThat(ProofRequirements.of(false, 1, 2, true, true, true, true, true)
                        .palletReturnRequired())
                .isTrue();
    }
}
