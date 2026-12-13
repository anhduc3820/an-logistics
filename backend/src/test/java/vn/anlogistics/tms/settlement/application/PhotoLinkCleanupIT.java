package vn.anlogistics.tms.settlement.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.settlement.infrastructure.PhotoLinkStore;

/** P17-T01a: đường dẫn ảnh hết hạn bị dọn lúc 03:00 (Đ-09). */
class PhotoLinkCleanupIT extends IntegrationTestBase {

    static final Instant NOW = Instant.parse("2026-12-13T20:00:00Z");

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PhotoLinkStore store;

    @Test
    void P17_cleansExpiredPhotoLinks() {
        jdbc.sql("delete from settlement.photo_links").update();
        insert("P17EXPIRED", NOW.minusSeconds(1));
        insert("P17ACTIVE", NOW.plusSeconds(3600));

        new PhotoLinkCleanupJob(store, Clock.fixed(NOW, ZoneOffset.UTC)).deleteExpired();

        assertThat(jdbc.sql("select code from settlement.photo_links")
                        .query(String.class)
                        .list())
                .containsExactly("P17ACTIVE");
    }

    private void insert(String code, Instant expiresAt) {
        jdbc.sql("insert into settlement.photo_links (code, company_id, proof_id, s3_key, expires_at)"
                        + " values (?, ?, ?, 'k', ?)")
                .params(code, UUID.randomUUID(), UUID.randomUUID(), Timestamp.from(expiresAt))
                .update();
    }
}
