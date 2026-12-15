package vn.anlogistics.tms.execution.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class ProofRetentionPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    @Test
    void RET_dueWhenOlderThanDefaultMonths() {
        assertThat(ProofRetentionPolicy.isDue(Instant.parse("2024-12-01T00:00:00Z"), NOW, null, 24))
                .isTrue();
    }

    @Test
    void RET_notDueWhenWithinDefaultMonths() {
        assertThat(ProofRetentionPolicy.isDue(Instant.parse("2025-01-01T00:00:00Z"), NOW, null, 24))
                .isFalse();
    }

    @Test
    void RET_longerCustomerRetentionKeepsProof() {
        assertThat(ProofRetentionPolicy.isDue(Instant.parse("2024-06-01T00:00:00Z"), NOW, (short) 36, 24))
                .isFalse();
    }

    @Test
    void RET_shorterCustomerRetentionExpiresEarlier() {
        assertThat(ProofRetentionPolicy.isDue(Instant.parse("2026-01-01T00:00:00Z"), NOW, (short) 6, 24))
                .isTrue();
    }
}
