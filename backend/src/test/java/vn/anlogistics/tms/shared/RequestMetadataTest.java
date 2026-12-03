package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RequestMetadataTest {

    @Test
    void storesAndClearsClientIpAndUserAgent() {
        try {
            RequestMetadata.set("203.0.113.10", "Mozilla/5.0");
            assertThat(RequestMetadata.clientIp()).isEqualTo("203.0.113.10");
            assertThat(RequestMetadata.userAgent()).isEqualTo("Mozilla/5.0");
            assertThat(AuditActions.PERSONAL_DATA_VIEWED).isEqualTo("PERSONAL_DATA_VIEWED");
            assertThat(AuditActions.PERSONAL_DATA_EXPORTED).isEqualTo("PERSONAL_DATA_EXPORTED");
        } finally {
            RequestMetadata.clear();
        }
        assertThat(RequestMetadata.clientIp()).isNull();
        assertThat(RequestMetadata.userAgent()).isNull();
    }
}
