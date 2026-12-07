package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ProofRequirementsTest {

    @Test
    void BR12_deliveryTaskCopiesEveryCustomerRequirement() {
        var proof = ProofRequirements.of(false, 1, 3, true, true, true, true);

        assertThat(proof).isEqualTo(new ProofRequirements(3, true, true, true, true));
    }

    @Test
    void BR12_pickupTaskOnlyRequiresPickupPhotos() {
        var proof = ProofRequirements.of(true, 1, 3, true, true, true, true);

        assertThat(proof).isEqualTo(new ProofRequirements(1, false, false, false, false));
    }
}
