package vn.anlogistics.tms.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;

import io.restassured.response.Response;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** Danh sách, sửa và huỷ chuyến (DSP-01) trên PostGIS thật. */
class TripEditingIT extends TripScenario {

    @Test
    void addingAndRemovingOrdersKeepsTheOtherTasks() {
        var dispatcher = login("DISPATCHER");
        String first = order(dispatcher, customer());
        String second = order(dispatcher, customer());
        String trip = createTrip(dispatcher, first);

        update(dispatcher, trip, List.of(first, second), null, List.of())
                .then()
                .statusCode(200)
                .body("stops", hasSize(4))
                .body("waybillVersion", equalTo(2));

        update(dispatcher, trip, List.of(second), null, List.of()).then().statusCode(200);

        assertThat(taskStatuses(trip, first)).containsOnly("CANCELLED");
        assertThat(taskStatuses(trip, second)).containsOnly("PENDING");
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(pointStatuses(first)).containsOnly("UNPLANNED"));
    }

    @Test
    void reorderingStopsChangesTheirSequence() {
        var dispatcher = login("DISPATCHER");
        String order = order(dispatcher, customer());
        String trip = createTrip(dispatcher, order);
        List<String> stops = new ArrayList<>(
                as(dispatcher).get("/api/v1/trips/" + trip).then().extract().path("stops.id"));
        Collections.reverse(stops);

        update(dispatcher, trip, List.of(order), stops, List.of())
                .then()
                .statusCode(200)
                .body("stops.id", equalTo(stops));

        update(dispatcher, trip, List.of(order), List.of(stops.getFirst()), List.of())
                .then()
                .statusCode(422)
                .body("errors[0].code", equalTo("STOP_SEQUENCE_INVALID"));
    }

    @Test
    void BR07_updateRejectsOverCapacityOnAssignedTrip() {
        var dispatcher = login("DISPATCHER");
        String first = order(dispatcher, customer());
        String second = order(dispatcher, customer());
        String trip = createTrip(dispatcher, first);
        UUID vehicle = vehicle();
        jdbc.sql("update fleet.vehicles set payload_kg = 1500 where id = :id")
                .param("id", vehicle)
                .update();
        assign(dispatcher, trip, driver(), vehicle);

        // điểm mới nối cuối: giao đơn một xong mới lấy đơn hai nên tải không chồng nhau
        List<String> stops = update(dispatcher, trip, List.of(first, second), null, List.of())
                .then()
                .statusCode(200)
                .extract()
                .path("stops.id");

        // lấy cả hai rồi mới giao thì 2 000 kg vượt 1 500 kg
        var overlapping = List.of(stops.get(0), stops.get(2), stops.get(1), stops.get(3));
        update(dispatcher, trip, List.of(first, second), overlapping, List.of())
                .then()
                .statusCode(422)
                .body("errors[0].code", equalTo("OVER_CAPACITY"));
        as(dispatcher).get("/api/v1/trips/" + trip).then().body("stops.id", equalTo(stops));
    }

    @Test
    void tasksAddedAfterDispatchCarryProofRequirements() {
        var dispatcher = login("DISPATCHER");
        String first = order(dispatcher, customer());
        String second = order(dispatcher, customer());
        String trip = createTrip(dispatcher, first);
        assign(dispatcher, trip, driver(), vehicle());
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/dispatch")
                .then()
                .statusCode(200);

        update(dispatcher, trip, List.of(first, second), null, List.of()).then().statusCode(200);

        assertThat(jdbc.sql("select max(required_photos) from dispatch.stop_tasks where order_id = :id")
                        .param("id", UUID.fromString(second))
                        .query(Integer.class)
                        .single())
                .isEqualTo(2);
    }

    @Test
    void cancelNeedsAReasonAndReturnsPointsToTheQueue() {
        var dispatcher = login("DISPATCHER");
        String order = order(dispatcher, customer());
        String trip = createTrip(dispatcher, order);

        cancel(dispatcher, trip, null).then().statusCode(422).body("code", equalTo("REASON_REQUIRED"));

        cancel(dispatcher, trip, "NO_VEHICLE").then().statusCode(200).body("status", equalTo("CANCELLED"));

        assertThat(taskStatuses(trip, order)).containsOnly("CANCELLED");
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(pointStatuses(order)).containsOnly("UNPLANNED"));
        cancel(dispatcher, trip, "NO_VEHICLE").then().statusCode(409);
    }

    @Test
    void listFiltersByVietnamDayAndStatus() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        String start =
                as(dispatcher).get("/api/v1/trips/" + trip).then().extract().path("plannedStartAt");
        LocalDate day = LocalDate.ofInstant(Instant.parse(start), ZoneId.of("Asia/Ho_Chi_Minh"));

        as(dispatcher)
                .get("/api/v1/trips?date=" + day + "&status=DRAFT")
                .then()
                .statusCode(200)
                .body("items.id", hasItem(trip));
        as(dispatcher)
                .get("/api/v1/trips?date=" + day + "&status=CANCELLED")
                .then()
                .statusCode(200)
                .body("total", equalTo(0));
    }

    private Response update(
            Session dispatcher, String trip, List<String> orderIds, List<String> sequence, List<String> acknowledged) {
        var current = as(dispatcher)
                .get("/api/v1/trips/" + trip)
                .then()
                .statusCode(200)
                .extract();
        var body = new java.util.HashMap<String, Object>();
        body.put("orderIds", orderIds);
        body.put("stopSequence", sequence);
        body.put("plannedStartAt", current.path("plannedStartAt"));
        body.put("plannedEndAt", current.path("plannedEndAt"));
        body.put("acknowledgedWarnings", acknowledged);
        body.put("version", current.path("version"));
        return as(dispatcher).body(body).put("/api/v1/trips/" + trip);
    }

    private Response cancel(Session dispatcher, String trip, String reasonCode) {
        var body = new java.util.HashMap<String, Object>();
        body.put("reasonCode", reasonCode);
        body.put("version", tripVersion(dispatcher, trip));
        return as(dispatcher).body(body).post("/api/v1/trips/" + trip + "/cancel");
    }

    private List<String> taskStatuses(String trip, String order) {
        return jdbc.sql("""
                        select t.status from dispatch.stop_tasks t join dispatch.stops s on s.id = t.stop_id
                        where s.trip_id = :trip and t.order_id = :order""")
                .param("trip", UUID.fromString(trip))
                .param("order", UUID.fromString(order))
                .query(String.class)
                .list();
    }

    private List<String> pointStatuses(String order) {
        return jdbc.sql("select status from ordering.order_points where order_id = :id")
                .param("id", UUID.fromString(order))
                .query(String.class)
                .list();
    }
}
