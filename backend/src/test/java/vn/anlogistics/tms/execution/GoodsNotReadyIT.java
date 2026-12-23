package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Đ-63 (DEC-08, BR-05): hàng chưa sẵn sàng là lấy hàng thất bại; hẹn lại điểm lấy rồi giao. */
class GoodsNotReadyIT extends DriverTripScenario {

    @Test
    void DEC08_notReadyThenRescheduledPickupGivesOneStatementLineWithTheVainJourney() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String orderId = order(dispatcher, customer());
        String tripId = startTrip(dispatcher, driver, orderId);
        var stops = stops(driver, tripId);

        send(driver, arrive(tripId, stops.get(0)));
        send(driver, notReady(tripId, stops.get(0)));

        awaitOrder(dispatcher, orderId, "PICKING_UP");
        // không còn gì để giao: việc giao rời chuyến, nhưng đơn chưa xếp lại được khi chưa hẹn lại điểm lấy
        assertThat(taskStatus(tripId, orderId, "DELIVERY")).isEqualTo("CANCELLED");
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(
                        () -> assertThat(pointStatus(orderId, "DELIVERY", 1)).isEqualTo("UNPLANNED"));
        as(dispatcher).get("/api/v1/dispatch-board").then().body("waitingOrders.id", not(hasItem(orderId)));

        reschedulePickup(dispatcher, orderId);
        awaitOrder(dispatcher, orderId, "UNASSIGNED");
        as(dispatcher).get("/api/v1/dispatch-board").then().body("waitingOrders.id", hasItem(orderId));

        String second = createOutsourcedTrip(dispatcher, carrier(), orderId);
        completeByBackfill(dispatcher, second, putJpeg());

        awaitOrder(dispatcher, orderId, "DONE");
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(() -> assertThat(statementLines(orderId)).isEqualTo(1));
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(() -> assertThat(jdbc.sql("select count(*) from settlement.statement_lines l,"
                                        + " jsonb_array_elements(l.data->'stops') s"
                                        + " where l.order_id = :id and s->>'pointType' = 'PICKUP'"
                                        + " and s->>'result' = 'FAILED'")
                                .param("id", UUID.fromString(orderId))
                                .query(Integer.class)
                                .single())
                        .isEqualTo(1));
    }

    @Test
    void BR05_rearrangedPickupEndsWithTheLastDelivery() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String orderId = order(
                dispatcher,
                customer(),
                List.of(
                        point(1, "PICKUP", "Kho Long Hậu"),
                        point(2, "PICKUP", "Kho Tân Tạo"),
                        point(3, "DELIVERY", "Đại lý A")));
        String tripId = startTrip(dispatcher, driver, orderId);
        var stops = stops(driver, tripId);

        send(driver, arrive(tripId, stops.get(0)));
        send(driver, complete(tripId, stops.get(0)));
        send(driver, arrive(tripId, stops.get(1)));
        send(driver, notReady(tripId, stops.get(1)));
        // kho đầu đã có hàng: việc giao ở lại chuyến
        assertThat(taskStatus(tripId, orderId, "DELIVERY")).isEqualTo("PENDING");
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(jdbc.sql("select count(*) from ordering.order_points"
                                        + " where order_id = :id and status = 'FAILED'")
                                .param("id", UUID.fromString(orderId))
                                .query(Integer.class)
                                .single())
                        .isEqualTo(1));

        reschedulePickup(dispatcher, orderId);
        String second = createTrip(dispatcher, orderId);
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(
                        () -> assertThat(pointStatus(orderId, "PICKUP", 2)).isEqualTo("PLANNED"));

        send(driver, arrive(tripId, stops.get(2)));
        send(driver, complete(tripId, stops.get(2)));

        awaitOrder(dispatcher, orderId, "DONE_WITH_ISSUES");
        assertThat(pointStatus(orderId, "PICKUP", 2)).isEqualTo("CANCELLED");
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(
                        () -> assertThat(taskStatus(second, orderId, "PICKUP")).isEqualTo("CANCELLED"));
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(jdbc.sql("select count(*) from dispatch.work_items"
                                        + " where order_id = :id and title like 'Đơn đã giao xong%'")
                                .param("id", UUID.fromString(orderId))
                                .query(Integer.class)
                                .single())
                        .isEqualTo(1));
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(() -> assertThat(statementLines(orderId)).isEqualTo(1));
        // mỗi nơi nhận có một dòng outbox, nên đếm theo mã sự kiện
        assertThat(jdbc.sql(
                                "select count(distinct serialized_event::jsonb->>'eventId') from shared.event_publication"
                                        + " where event_type like '%.OrderCompleted' and serialized_event like '%' || :id || '%'")
                        .param("id", orderId)
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
    }

    private List<Map<String, Object>> notReady(String tripId, Map<String, Object> stop) {
        return List.of(
                event(
                        "TASK_ISSUE_REPORTED",
                        tripId,
                        stop,
                        Map.of(
                                "issueType",
                                "NOT_READY",
                                "reasonCode",
                                "OTHER",
                                "note",
                                "Kho chưa đóng hàng",
                                "photoKeys",
                                List.of(putJpeg()))),
                event("STOP_DEPARTED", tripId, stop, Map.of()));
    }

    private void reschedulePickup(Session dispatcher, String orderId) {
        var detail = as(dispatcher)
                .get("/api/v1/orders/" + orderId)
                .then()
                .statusCode(200)
                .extract();
        as(dispatcher)
                .body(Map.of(
                        "pointId",
                        detail.<String>path("points.find { it.type == 'PICKUP' && it.status == 'FAILED' }.id"),
                        "reasonCode",
                        "CUSTOMER_REQUESTED",
                        "version",
                        detail.<Integer>path("order.version")))
                .post("/api/v1/orders/" + orderId + "/reschedule")
                .then()
                .statusCode(200);
    }

    private String pointStatus(String orderId, String type, int attempt) {
        return jdbc.sql("select status from ordering.order_points where order_id = :id and type = :type"
                        + " and attempt_no = :attempt order by seq limit 1")
                .param("id", UUID.fromString(orderId))
                .param("type", type)
                .param("attempt", attempt)
                .query(String.class)
                .single();
    }

    private String taskStatus(String tripId, String orderId, String type) {
        return jdbc.sql("select t.status from dispatch.stop_tasks t join dispatch.stops s on s.id = t.stop_id"
                        + " join ordering.order_points p on p.id = t.order_point_id"
                        + " where s.trip_id = :trip and t.order_id = :id and p.type = :type")
                .param("trip", UUID.fromString(tripId))
                .param("id", UUID.fromString(orderId))
                .param("type", type)
                .query(String.class)
                .single();
    }
}
