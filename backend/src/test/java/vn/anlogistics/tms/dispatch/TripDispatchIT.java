package vn.anlogistics.tms.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** Gửi, thu hồi, và đơn đổi sau khi đã vào chuyến (P09-T01e). */
class TripDispatchIT extends TripScenario {

    @Test
    void BR12_dispatchCopiesCustomerProofRulesIntoTasks() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver(), vehicle());

        act(dispatcher, trip, "dispatch").then().statusCode(200).body("status", equalTo("DISPATCHED"));

        var rows = jdbc.sql("""
                        select t.required_photos, t.signature_required
                        from dispatch.stop_tasks t join dispatch.stops s on s.id = t.stop_id
                        where s.trip_id = :id order by s.seq""").param("id", UUID.fromString(trip)).query().listOfRows();
        assertThat(rows.get(0)).containsEntry("signature_required", false);
        assertThat(((Number) rows.get(1).get("required_photos")).intValue()).isEqualTo(2);
        assertThat(rows.get(1)).containsEntry("signature_required", true);
    }

    @Test
    void dispatchWithoutDriverIsRejected() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));

        act(dispatcher, trip, "dispatch").then().statusCode(422).body("errors[0].code", equalTo("TRIP_NOT_ASSIGNED"));
    }

    @Test
    void recallReturnsTripToDraft() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver(), vehicle());
        act(dispatcher, trip, "dispatch").then().statusCode(200);

        act(dispatcher, trip, "recall").then().statusCode(200).body("status", equalTo("DRAFT"));
    }

    @Test
    void cancellingOrderCancelsItsTasksAndBumpsWaybill() {
        var dispatcher = login("DISPATCHER");
        String order = order(dispatcher, customer());
        String trip = createTrip(dispatcher, order);
        awaitOrderStatus(order, "ASSIGNED");

        Number version =
                as(dispatcher).get("/api/v1/orders/" + order).then().extract().path("order.version");
        as(dispatcher)
                .body(Map.of("reasonCode", "CUSTOMER_CANCELLED", "version", version))
                .post("/api/v1/orders/" + order + "/cancel")
                .then()
                .statusCode(200);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(taskStatuses(trip)).containsOnly("CANCELLED");
            as(dispatcher).get("/api/v1/trips/" + trip).then().body("waybillVersion", equalTo(2));
        });
    }

    @Test
    void editingOrderOnDispatchedTripBumpsWaybill() {
        var dispatcher = login("DISPATCHER");
        var customer = customer();
        String order = order(dispatcher, customer);
        String trip = createTrip(dispatcher, order);
        assign(dispatcher, trip, driver(), vehicle());
        act(dispatcher, trip, "dispatch").then().statusCode(200);
        awaitOrderStatus(order, "ASSIGNED");
        var detail = as(dispatcher).get("/api/v1/orders/" + order).then().extract();
        Number version = detail.path("order.version");
        List<Map<String, Object>> points = detail.path("points");

        as(dispatcher)
                .body(Map.of(
                        "sourceChannel", "PHONE",
                        "cargoDescription", "Gạo bao",
                        "totalWeightKg", 1000,
                        "notes", "Gọi trước khi tới",
                        "points", points,
                        "reasonCode", "DATA_ENTRY_ERROR",
                        "version", version))
                .put("/api/v1/orders/" + order)
                .then()
                .statusCode(200);

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(
                        () -> as(dispatcher).get("/api/v1/trips/" + trip).then().body("waybillVersion", equalTo(3)));
        assertThat(taskStatuses(trip)).containsOnly("PENDING");
    }

    private io.restassured.response.Response act(Session dispatcher, String tripId, String verb) {
        return as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/" + verb);
    }

    private void awaitOrderStatus(String orderId, String status) {
        await().atMost(Duration.ofSeconds(10))
                .until(() -> jdbc.sql("select status from ordering.orders where id = :id")
                        .param("id", UUID.fromString(orderId))
                        .query(String.class)
                        .single()
                        .equals(status));
    }

    private List<String> taskStatuses(String tripId) {
        return jdbc.sql("""
                        select t.status from dispatch.stop_tasks t join dispatch.stops s on s.id = t.stop_id
                        where s.trip_id = :id""")
                .param("id", UUID.fromString(tripId))
                .query(String.class)
                .list();
    }
}
