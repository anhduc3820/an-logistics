package vn.anlogistics.tms.shared.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;

/** Các nhánh của kho khoá chống gửi trùng: giữ 24 giờ (tab 4), yêu cầu còn đang chạy → xung đột (Đ-31). */
class IdempotencyStoreIT extends IntegrationTestBase {

    static final Instant T0 = Instant.parse("2026-12-10T03:00:00Z");

    @Autowired
    JdbcClient jdbc;

    private IdempotencyStore storeAt(Instant now) {
        return new IdempotencyStore(jdbc, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void requestStillRunningIsConflict() {
        var user = UUID.randomUUID();
        var key = UUID.randomUUID();
        var store = storeAt(T0);

        assertThat(store.claim(user, key, UUID.randomUUID(), "POST", "/x", "h"))
                .isInstanceOf(IdempotencyStore.Fresh.class);
        assertThat(store.claim(user, key, UUID.randomUUID(), "POST", "/x", "h"))
                .isInstanceOf(IdempotencyStore.Conflict.class);
    }

    @Test
    void completedKeyReplaysWithin24Hours() {
        var user = UUID.randomUUID();
        var key = UUID.randomUUID();
        var company = UUID.randomUUID();
        storeAt(T0).claim(user, key, company, "POST", "/x", "h");
        storeAt(T0).complete(user, key, 201, "{\"id\":\"1\"}");

        var claim = storeAt(T0.plusSeconds(23 * 3600)).claim(user, key, company, "POST", "/x", "h");

        assertThat(claim).isInstanceOf(IdempotencyStore.Replay.class);
        assertThat(((IdempotencyStore.Replay) claim).status()).isEqualTo(201);
    }

    @Test
    void keyOlderThan24HoursIsFreshAgain() {
        var user = UUID.randomUUID();
        var key = UUID.randomUUID();
        var company = UUID.randomUUID();
        storeAt(T0).claim(user, key, company, "POST", "/x", "h");
        storeAt(T0).complete(user, key, 201, "{\"id\":\"1\"}");

        var claim = storeAt(T0.plusSeconds(25 * 3600)).claim(user, key, company, "POST", "/x", "other-hash");

        assertThat(claim).isInstanceOf(IdempotencyStore.Fresh.class);
    }
}
