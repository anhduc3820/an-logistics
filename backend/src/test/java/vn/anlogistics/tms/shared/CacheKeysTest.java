package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Khoá cache {@code tms:{env}:cache:{name}::{companyId}:{key}}; danh mục toàn hệ thống dùng {@code global} (ADR-20). */
class CacheKeysTest {

    @Test
    void companyScopedKey() {
        var company = UUID.fromString("0190a5c4-0000-7000-8000-000000000001");
        assertThat(CacheKeys.company(company, "driver.min_app_version"))
                .isEqualTo("0190a5c4-0000-7000-8000-000000000001:driver.min_app_version");
    }

    @Test
    void globalKey() {
        assertThat(CacheKeys.global("C1")).isEqualTo("global:C1");
    }

    @Test
    void prefixFollowsAdr20() {
        assertThat(CacheKeys.prefix("prod", "settings")).isEqualTo("tms:prod:cache:settings::");
    }
}
