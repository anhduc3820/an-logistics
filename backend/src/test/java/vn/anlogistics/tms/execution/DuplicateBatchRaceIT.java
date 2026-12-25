package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import vn.anlogistics.tms.ConcurrentTransactions;
import vn.anlogistics.tms.shared.Actor;

/** T-08 (TC-107-I2, ENG-107): điện thoại gửi lại cùng một lô khi lần gửi trước còn đang xử lý (BR-15, BR-16). */
class DuplicateBatchRaceIT extends DriverTripScenario {

    @Autowired
    PlatformTransactionManager transactionManager;

    @Test
    void BR15_T08_sameBatchTwiceInParallelIsAppliedOnce() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String tripId = startTrip(dispatcher, driver, order(dispatcher, customer()));
        var pickup = stops(driver, tripId).getFirst();
        send(driver, arrive(tripId, pickup));
        var completed = complete(tripId, pickup).getFirst();
        var body = Map.of("deviceId", UUID.randomUUID(), "events", List.of(completed));

        List<String> results;
        try (var parallel = new ConcurrentTransactions(jdbc, transactionManager)) {
            // cả hai lần gửi đã thấy eventId chưa có rồi mới cùng đợi khoá chuyến
            var holder = parallel.start(
                    new Actor(dispatcher.userId(), company(), Set.of("DISPATCHER")), () -> lockTrip(tripId));
            holder.awaitWorked();
            var first = CompletableFuture.supplyAsync(() -> sendBatch(driver, body));
            var second = CompletableFuture.supplyAsync(() -> sendBatch(driver, body));
            awaitTwoWaitingForTheTrip();
            holder.commit();
            results = List.of(first.join(), second.join());
        }

        assertThat(results).containsExactlyInAnyOrder("APPLIED", "DUPLICATE");
        var eventId = (UUID) completed.get("eventId");
        assertThat(count("select count(*) from execution.driver_events where id = :id", eventId))
                .isEqualTo(1);
        // hai ảnh và một chữ ký, không nhân đôi
        assertThat(count("select count(*) from execution.proofs where event_id = :id", eventId))
                .isEqualTo(3);
        assertThat(publicationsOf("StopTaskCompleted", tripId)).isEqualTo(1);
        assertThat(publicationsOf("SyncConflictDetected", tripId)).isZero();
    }

    private UUID lockTrip(String tripId) {
        return jdbc.sql("select id from dispatch.trips where id = :id for update")
                .param("id", UUID.fromString(tripId))
                .query(UUID.class)
                .single();
    }

    private String sendBatch(Driver driver, Map<String, Object> body) {
        return as(driver.session())
                .body(body)
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .extract()
                .path("results[0].result");
    }

    private void awaitTwoWaitingForTheTrip() {
        await().atMost(Duration.ofSeconds(8))
                .until(() -> jdbc.sql("""
                                select count(*) from pg_stat_activity
                                where cardinality(pg_blocking_pids(pid)) > 0
                                  and query like '%from dispatch.trips%for update%'""").query(Integer.class).single() == 2);
    }

    private long count(String sql, UUID id) {
        return jdbc.sql(sql).param("id", id).query(Long.class).single();
    }

    /** Số sự kiện khác nhau của chuyến; mỗi nơi nhận có một dòng riêng nên đếm theo {@code eventId}. */
    private long publicationsOf(String type, String tripId) {
        return jdbc.sql("""
                        select count(distinct cast(serialized_event as jsonb)->>'eventId')
                        from shared.event_publication
                        where event_type like :type and serialized_event like :trip""")
                .param("type", "%." + type)
                .param("trip", "%" + tripId + "%")
                .query(Long.class)
                .single();
    }
}
