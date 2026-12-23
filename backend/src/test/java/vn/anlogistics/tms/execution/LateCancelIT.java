package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

import io.restassured.response.ValidatableResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** BR-04, BR-06: huỷ muộn luôn để lại đúng một việc cho hàng còn trên xe (ENG-204, ENG-205). */
class LateCancelIT extends DriverTripScenario {

    @Test
    void BR06_cancelAfterOneOfTwoDeliveriesIsSettledWithAManualReturnOrder() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String orderId = order(
                dispatcher,
                customer(),
                List.of(
                        point(1, "PICKUP", "Kho Long Hậu"),
                        point(2, "DELIVERY", "Đại lý A"),
                        point(3, "DELIVERY", "Đại lý B")));
        String tripId = startTrip(dispatcher, driver, orderId);
        var stops = stops(driver, tripId);
        for (var stop : stops.subList(0, 2)) {
            send(driver, arrive(tripId, stop));
            send(driver, complete(tripId, stop));
        }
        awaitOrder(dispatcher, orderId, "PARTIALLY_DONE");

        cancel(dispatcher, orderId);

        String item = onlyCancelItem(orderId, tripId);
        // không đoán được phần nào còn trên xe nên không gắn thẳng vào chuyến
        resolve(dispatcher, item, "ATTACH_TO_TRIP").statusCode(409).body("code", equalTo("INVALID_STATE_TRANSITION"));
        resolve(dispatcher, item, "MANUAL").statusCode(200).body("status", equalTo("CLOSED"));
        createReturn(dispatcher, orderId).body("order.type", equalTo("RETURN"));
    }

    @Test
    void BR26_cancelAfterTransferReturnsTheGoodsOnTheSecondTrip() {
        var dispatcher = login("DISPATCHER");
        var firstDriver = driver();
        String orderId = order(dispatcher, customer());
        String first = startTrip(dispatcher, firstDriver, orderId);
        var pickup = stops(firstDriver, first).getFirst();
        send(firstDriver, arrive(first, pickup));
        send(firstDriver, complete(first, pickup));
        awaitOrder(dispatcher, orderId, "IN_TRANSIT");

        String second = as(dispatcher)
                .body(Map.of(
                        "reasonCode",
                        "BREAKDOWN",
                        "reasonNote",
                        "Nổ lốp giữa đường",
                        "version",
                        tripVersion(dispatcher, first)))
                .post("/api/v1/trips/" + first + "/transfer")
                .then()
                .statusCode(200)
                .extract()
                .path("newTrip.id");
        var secondDriver = driver();
        start(dispatcher, secondDriver, second);

        cancel(dispatcher, orderId);

        String item = onlyCancelItem(orderId, second);
        resolve(dispatcher, item, "ATTACH_TO_TRIP").statusCode(200).body("status", equalTo("CLOSED"));
        // hàng lên xe ở chuyến đầu; chuyến sau chỉ có việc giao trả nên được tính là chở hàng từ lúc xuất phát
        assertThat(returnTasks(orderId))
                .containsExactlyInAnyOrder("PICKUP DONE " + first, "DELIVERY PENDING " + second);

        var back = stops(secondDriver, second).getLast();
        send(secondDriver, arrive(second, back));
        send(secondDriver, complete(second, back));
        send(
                secondDriver,
                List.of(event(
                        "TRIP_COMPLETED", second, null, Map.of("odometerKm", 1080, "odometerPhotoKey", putJpeg()))));
        assertThat(returnTasks(orderId)).containsExactlyInAnyOrder("PICKUP DONE " + first, "DELIVERY DONE " + second);
        assertThat(jdbc.sql(
                                "select distinct serialized_event::jsonb->>'loadedAtStart' from shared.event_publication"
                                        + " where event_type like '%.TripCompleted' and serialized_event::jsonb->>'tripId' = :id")
                        .param("id", second)
                        .query(String.class)
                        .list())
                .containsExactly("true");
    }

    /** Đ-63: điểm lấy hẹn lại đã lên xe khác, nên đơn huỷ muộn có hàng trên hai xe và mỗi xe có một việc. */
    @Test
    void BR06_cancelWithGoodsOnTwoTrucksLeavesOneItemPerTruck() {
        var dispatcher = login("DISPATCHER");
        var firstDriver = driver();
        String orderId = order(
                dispatcher,
                customer(),
                List.of(
                        point(1, "PICKUP", "Kho Long Hậu"),
                        point(2, "PICKUP", "Kho Tân Tạo"),
                        point(3, "DELIVERY", "Đại lý A")));
        String first = startTrip(dispatcher, firstDriver, orderId);
        var stops = stops(firstDriver, first);
        send(firstDriver, arrive(first, stops.get(0)));
        send(firstDriver, complete(first, stops.get(0)));
        send(firstDriver, arrive(first, stops.get(1)));
        send(firstDriver, notReady(first, stops.get(1)));
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(jdbc.sql("select count(*) from ordering.order_points"
                                        + " where order_id = :id and status = 'FAILED'")
                                .param("id", UUID.fromString(orderId))
                                .query(Integer.class)
                                .single())
                        .isEqualTo(1));
        reschedulePickup(dispatcher, orderId);
        var secondDriver = driver();
        String second = startTrip(dispatcher, secondDriver, orderId);
        var again = stops(secondDriver, second).getFirst();
        send(secondDriver, arrive(second, again));
        send(secondDriver, complete(second, again));
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(
                        () -> assertThat(pointStatus(orderId, "PICKUP", 2)).isEqualTo("DONE"));

        cancel(dispatcher, orderId);

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(
                        () -> assertThat(cancelItems(orderId, "trip_id")).containsExactlyInAnyOrder(first, second));
        for (String item : cancelItems(orderId, "id")) {
            resolve(dispatcher, item, "ATTACH_TO_TRIP")
                    .statusCode(409)
                    .body("code", equalTo("INVALID_STATE_TRANSITION"));
            resolve(dispatcher, item, "MANUAL").statusCode(200).body("status", equalTo("CLOSED"));
            // mỗi xe một đơn trả; không biết xe chở phần nào nên không chép tổng của cả đơn (Đ-63 mục 8)
            createReturn(dispatcher, orderId)
                    .body("order.type", equalTo("RETURN"))
                    .body("order.totalWeightKg", nullValue());
        }
        assertThat(returnTasks(orderId)).isEmpty();
    }

    /** Đ-63 mục 8, TC-204-I4: đã tạo đơn trả bằng tay thì việc cần xử lý không gắn thêm đơn trả cho cùng số hàng. */
    @Test
    void BR06_returnOrderMadeByHandIsNotAttachedAgain() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String orderId = order(dispatcher, customer());
        String tripId = startTrip(dispatcher, driver, orderId);
        var pickup = stops(driver, tripId).getFirst();
        send(driver, arrive(tripId, pickup));
        send(driver, complete(tripId, pickup));
        awaitOrder(dispatcher, orderId, "IN_TRANSIT");
        cancel(dispatcher, orderId);
        String item = onlyCancelItem(orderId, tripId);

        createReturn(dispatcher, orderId);

        resolve(dispatcher, item, "ATTACH_TO_TRIP").statusCode(409).body("code", equalTo("INVALID_STATE_TRANSITION"));
        resolve(dispatcher, item, "MANUAL").statusCode(200).body("status", equalTo("CLOSED"));
        assertThat(jdbc.sql("select count(*) from ordering.orders where return_of_order_id = :id")
                        .param("id", UUID.fromString(orderId))
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void BR04_cancelOfASkippedOrderLeavesOneItem(boolean plannedAgain) {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String orderId = order(dispatcher, customer());
        String tripId = startTrip(dispatcher, driver, orderId);
        var stops = stops(driver, tripId);
        send(driver, arrive(tripId, stops.get(0)));
        send(driver, complete(tripId, stops.get(0)));
        send(
                driver,
                List.of(
                        event("STOP_SKIPPED", tripId, stops.get(1), Map.of("reasonCode", "GATE_CLOSED")),
                        event(
                                "TRIP_COMPLETED",
                                tripId,
                                null,
                                Map.of("odometerKm", 1120, "odometerPhotoKey", putJpeg()))));
        awaitOrder(dispatcher, orderId, "IN_TRANSIT");
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(jdbc.sql("select count(*) from ordering.order_points"
                                        + " where order_id = :id and type = 'DELIVERY' and status = 'UNPLANNED'")
                                .param("id", UUID.fromString(orderId))
                                .query(Integer.class)
                                .single())
                        .isEqualTo(1));
        String itemTrip = plannedAgain ? createTrip(dispatcher, orderId) : tripId;

        cancel(dispatcher, orderId);

        onlyCancelItem(orderId, itemTrip);
    }

    private ValidatableResponse createReturn(Session dispatcher, String orderId) {
        return as(dispatcher)
                .body(Map.of(
                        "reasonCode",
                        "WRONG_ADDRESS",
                        "reasonNote",
                        "Khách huỷ phần còn lại",
                        "photoKeys",
                        List.of(uploadForOrder(dispatcher, orderId))))
                .post("/api/v1/orders/" + orderId + "/return")
                .then()
                .statusCode(201);
    }

    /** Ảnh của văn phòng phải được tải lên cho chính đơn đó. */
    private String uploadForOrder(Session dispatcher, String orderId) {
        String key = as(dispatcher)
                .body(Map.of("contentType", "image/jpeg", "contentLength", 1000))
                .post("/api/v1/orders/" + orderId + "/uploads")
                .then()
                .statusCode(200)
                .extract()
                .path("key");
        // kho thử không nhận PUT từ URL ký sẵn nên ghi tệp trực tiếp như trình duyệt đã tải lên
        return putJpeg(key);
    }

    private void cancel(Session dispatcher, String orderId) {
        int version = as(dispatcher)
                .get("/api/v1/orders/" + orderId)
                .then()
                .statusCode(200)
                .extract()
                .path("order.version");
        as(dispatcher)
                .body(Map.of("reasonCode", "CUSTOMER_CANCELLED", "version", version))
                .post("/api/v1/orders/" + orderId + "/cancel")
                .then()
                .statusCode(200)
                .body("order.status", equalTo("CANCELLED"));
    }

    private ValidatableResponse resolve(Session dispatcher, String itemId, String mode) {
        return as(dispatcher)
                .body(Map.of("mode", mode, "version", 0))
                .post("/api/v1/work-items/" + itemId + "/resolve-return")
                .then();
    }

    /** Đúng một việc do huỷ muộn, nằm trên chuyến mong đợi. */
    private String onlyCancelItem(String orderId, String tripId) {
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(cancelItems(orderId, "trip_id")).containsExactly(tripId));
        return cancelItems(orderId, "id").getFirst();
    }

    private List<String> cancelItems(String orderId, String column) {
        return jdbc.sql("select " + column + "::text from dispatch.work_items"
                        + " where order_id = :id and title like 'Đơn huỷ khi hàng đã lên xe%'")
                .param("id", UUID.fromString(orderId))
                .query(String.class)
                .list();
    }

    private List<String> returnTasks(String orderId) {
        return jdbc.sql("select p.type || ' ' || t.status || ' ' || s.trip_id from dispatch.stop_tasks t"
                        + " join dispatch.stops s on s.id = t.stop_id"
                        + " join ordering.order_points p on p.id = t.order_point_id"
                        + " join ordering.orders o on o.id = t.order_id"
                        + " where o.return_of_order_id = :id")
                .param("id", UUID.fromString(orderId))
                .query(String.class)
                .list();
    }
}
