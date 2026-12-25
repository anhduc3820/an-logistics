package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import vn.anlogistics.tms.ConcurrentTransactions;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.execution.infrastructure.BillableFactStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.events.tracking.TripDistanceMeasured;

/** TC-110-I1, DR-09: các lần tính dữ kiện song song của một chuyến không mất kết quả nào (ENG-110, BR-22, Đ-08). */
class BillableFactsRaceIT extends TripScenario {

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    BillableFactStore store;

    @Autowired
    ApplicationEventPublisher publisher;

    @Autowired
    FileStorage storage;

    private ConcurrentTransactions parallel;
    private Session dispatcher;
    private Actor actor;

    @BeforeEach
    void openTransactions() {
        parallel = new ConcurrentTransactions(jdbc, transactionManager);
        dispatcher = login("DISPATCHER");
        actor = new Actor(dispatcher.userId(), company(), Set.of("DISPATCHER"));
    }

    @AfterEach
    void closeTransactions() {
        parallel.close();
    }

    @Test
    void DR09_twoParallelCorrectionsLeaveTheSameKmEverywhere() {
        String orderId = order(dispatcher, customer());
        UUID tripId = completedTrip(orderId);

        var holder = parallel.start(actor, () -> lock(tripId));
        holder.awaitWorked();
        correctOdometerEnd(tripId, "203.0");
        correctOdometerEnd(tripId, "206.0");
        awaitListenersWaitingFor(tripId, 2);
        holder.commit();

        awaitRevision(tripId, 3);
        awaitListeners(tripId);
        assertThat(fact(tripId, "TOTAL_KM")).isEqualByComparingTo("106");
        assertThat(line(orderId, "totalKm")).isEqualByComparingTo("106");
    }

    @Test
    void DR09_parallelDistanceAndCorrectionAreBothInTheStatement() {
        String orderId = order(dispatcher, customer());
        UUID tripId = completedTrip(orderId);

        var holder = parallel.start(actor, () -> lock(tripId));
        holder.awaitWorked();
        parallel.start(actor, () -> publishDistance(tripId)).commit();
        correctOdometerEnd(tripId, "205.0");
        awaitListenersWaitingFor(tripId, 2);
        holder.commit();

        awaitRevision(tripId, 3);
        awaitListeners(tripId);
        for (var expected :
                Map.of("TOTAL_KM", "105", "LOADED_KM", "60", "EMPTY_KM", "38").entrySet()) {
            assertThat(fact(tripId, expected.getKey())).isEqualByComparingTo(expected.getValue());
        }
        assertThat(line(orderId, "totalKm")).isEqualByComparingTo("105");
        assertThat(line(orderId, "loadedKm")).isEqualByComparingTo("60");
        assertThat(line(orderId, "emptyKm")).isEqualByComparingTo("38");
    }

    /** Hai điểm giao lại của một đơn tại một điểm dừng cho hai dữ kiện cùng khoá: vẫn phải ghi được (EP-013-V13). */
    @Test
    void DR09_twoRedeliveredPointsAtOneStopDoNotBlockTheFacts() {
        String orderId = order(
                dispatcher,
                customer(),
                List.of(
                        point(1, "PICKUP", "Kho Long Hậu"),
                        point(2, "DELIVERY", "Đại lý A"),
                        point(3, "DELIVERY", "Đại lý A")));
        UUID tripId = completedTrip(orderId);
        jdbc.sql("update ordering.order_points set attempt_no = 2 where order_id = :id and type = 'DELIVERY'")
                .param("id", UUID.fromString(orderId))
                .update();
        jdbc.sql("""
                        update dispatch.stop_tasks set stop_id = (
                            select id from dispatch.stops where trip_id = :trip order by seq desc limit 1)
                        where order_point_id in (
                            select id from ordering.order_points where order_id = :order and type = 'DELIVERY')""")
                .param("trip", tripId)
                .param("order", UUID.fromString(orderId))
                .update();

        correctOdometerEnd(tripId, "204.0");

        awaitRevision(tripId, 2);
        awaitListeners(tripId);
        assertThat(line(orderId, "totalKm")).isEqualByComparingTo("104");
    }

    /** Chuyến đã hoàn thành, đồng hồ 100 → 200, dữ kiện lần đầu đã ghi. */
    private UUID completedTrip(String orderId) {
        UUID tripId = UUID.fromString(createOutsourcedTrip(dispatcher, carrier(), orderId));
        String photo = "proofs/" + company() + "/2026/12/" + UUID.randomUUID() + ".jpg";
        storage.putObject(
                FileStorage.Bucket.PROOFS,
                photo,
                new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9},
                "image/jpeg");
        completeByBackfill(dispatcher, tripId.toString(), photo);
        awaitRevision(tripId, 1);
        awaitListeners(tripId);
        jdbc.sql("update dispatch.trips set odometer_start_km = 100.0, odometer_end_km = 200.0 where id = :id")
                .param("id", tripId)
                .update();
        return tripId;
    }

    private boolean lock(UUID tripId) {
        store.lockTrip(company(), tripId);
        return true;
    }

    private boolean publishDistance(UUID tripId) {
        publisher.publishEvent(new TripDistanceMeasured(
                UUID.randomUUID(),
                Instant.now(),
                company(),
                tripId,
                new BigDecimal("98"),
                List.of(
                        new TripDistanceMeasured.Leg(UUID.randomUUID(), new BigDecimal("60"), true),
                        new TripDistanceMeasured.Leg(UUID.randomUUID(), new BigDecimal("38"), false)),
                false));
        return true;
    }

    private void correctOdometerEnd(UUID tripId, String value) {
        as(dispatcher)
                .body(Map.of(
                        "field",
                        "ODOMETER_END",
                        "newValue",
                        value,
                        "reasonCode",
                        "ODOMETER_MISREAD",
                        "reasonText",
                        "Đọc nhầm đồng hồ"))
                .post("/api/v1/trips/" + tripId + "/corrections")
                .then()
                .statusCode(201);
    }

    private void awaitListenersWaitingFor(UUID tripId, int count) {
        await().atMost(Duration.ofSeconds(8))
                .until(() -> jdbc.sql("""
                                select count(*) from pg_locks
                                where locktype = 'advisory' and not granted
                                  and ((classid::bigint << 32) | objid::bigint) = hashtextextended(:key, 0)""")
                                .param("key", "execution:billable-facts:" + company() + ":" + tripId)
                                .query(Integer.class)
                                .single()
                        == count);
    }

    private void awaitRevision(UUID tripId, int revision) {
        await().atMost(Duration.ofSeconds(15))
                .until(() ->
                        jdbc.sql("""
                                select coalesce(max(revision), 0) from execution.billable_facts
                                where trip_id = :trip""").param("trip", tripId).query(Integer.class).single() == revision);
    }

    /** Mọi sự kiện nhắc tới chuyến đã xử lý xong. */
    private void awaitListeners(UUID tripId) {
        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("""
                                select count(*) from shared.event_publication
                                where completion_date is null and serialized_event like :trip""")
                                .param("trip", "%" + tripId + "%")
                                .query(Long.class)
                                .single()
                        == 0);
    }

    private BigDecimal fact(UUID tripId, String type) {
        return jdbc.sql("""
                        select value_numeric from execution.billable_facts
                        where trip_id = :trip and fact_type = :type and order_id is null and stop_id is null""")
                .param("trip", tripId)
                .param("type", type)
                .query(BigDecimal.class)
                .single();
    }

    private BigDecimal line(String orderId, String field) {
        return jdbc.sql("""
                        select cast(data->>:field as numeric) from settlement.statement_lines
                        where order_id = :order""")
                .param("field", field)
                .param("order", UUID.fromString(orderId))
                .query(BigDecimal.class)
                .single();
    }
}
