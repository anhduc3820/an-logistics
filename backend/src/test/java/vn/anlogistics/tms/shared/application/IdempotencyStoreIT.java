package vn.anlogistics.tms.shared.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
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
        storeAt(T0).complete(user, key, T0, 201, "{\"id\":\"1\"}");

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
        storeAt(T0).complete(user, key, T0, 201, "{\"id\":\"1\"}");

        var claim = storeAt(T0.plusSeconds(25 * 3600)).claim(user, key, company, "POST", "/x", "other-hash");

        assertThat(claim).isInstanceOf(IdempotencyStore.Fresh.class);
    }

    /** TC-510-I1: máy chủ chết giữa chừng thì sau 5 phút gửi lại được, trước đó vẫn là đang chạy (Đ-72). */
    @Test
    void claimWithoutAnswerCanBeRetriedAfterFiveMinutes() {
        var user = UUID.randomUUID();
        var key = UUID.randomUUID();
        var company = UUID.randomUUID();
        storeAt(T0).claim(user, key, company, "POST", "/x", "h");

        assertThat(storeAt(T0.plusSeconds(300)).claim(user, key, company, "POST", "/x", "h"))
                .isInstanceOf(IdempotencyStore.Conflict.class);
        assertThat(storeAt(T0.plusSeconds(301)).claim(user, key, company, "POST", "/x", "other"))
                .isInstanceOf(IdempotencyStore.Conflict.class);
        assertThat(storeAt(T0.plusSeconds(301)).claim(user, key, company, "POST", "/x", "h"))
                .isEqualTo(new IdempotencyStore.Fresh(T0.plusSeconds(301)));
    }

    /** TC-510-I1: hai yêu cầu cùng lấy lại một khoá thì chỉ một được chạy. */
    @Test
    void staleClaimIsTakenOverOnlyOnce() throws Exception {
        var later = storeAt(T0.plusSeconds(600));
        for (int round = 0; round < 10; round++) {
            var user = UUID.randomUUID();
            var key = UUID.randomUUID();
            var company = UUID.randomUUID();
            storeAt(T0).claim(user, key, company, "POST", "/x", "h");
            var gate = new CountDownLatch(1);
            Callable<Boolean> attempt = () -> {
                gate.await();
                return later.claim(user, key, company, "POST", "/x", "h") instanceof IdempotencyStore.Fresh;
            };
            try (var pool = Executors.newFixedThreadPool(2)) {
                var first = pool.submit(attempt);
                var second = pool.submit(attempt);
                gate.countDown();
                assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
            }
        }
    }

    /** TC-510-I1: yêu cầu đầu chỉ chạy chậm; nó không ghi đè và không bỏ được khoá đã bị lấy lại. */
    @Test
    void lateAnswerOfTheFirstRequestChangesNothing() {
        var user = UUID.randomUUID();
        var key = UUID.randomUUID();
        var company = UUID.randomUUID();
        var takenAt = T0.plusSeconds(600);
        storeAt(T0).claim(user, key, company, "POST", "/x", "h");
        storeAt(takenAt).claim(user, key, company, "POST", "/x", "h");

        storeAt(takenAt).complete(user, key, T0, 201, "{\"id\":\"cu\"}");
        storeAt(takenAt).release(user, key, T0);
        assertThat(storeAt(takenAt).claim(user, key, company, "POST", "/x", "h"))
                .isInstanceOf(IdempotencyStore.Conflict.class);

        storeAt(takenAt).complete(user, key, takenAt, 201, null);
        assertThat(storeAt(takenAt).claim(user, key, company, "POST", "/x", "h"))
                .isEqualTo(new IdempotencyStore.Replay(201, null));
    }
}
