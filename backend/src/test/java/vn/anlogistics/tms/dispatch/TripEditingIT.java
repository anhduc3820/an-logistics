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
    void BR09_updateAsksToAcknowledgeNewScheduleOverlap() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        UUID vehicle = vehicle();
        String first = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, first, driver, vehicle);
        String order = order(dispatcher, customer());
        String second = createTrip(dispatcher, order);
        assign(dispatcher, second, driver, vehicle);
        var taken = as(dispatcher).get("/api/v1/trips/" + first).then().extract();
        var original = as(dispatcher).get("/api/v1/trips/" + second).then().extract();

        as(dispatcher)
                .body(Map.of(
                        "orderIds", List.of(order),
                        "plannedStartAt", taken.<String>path("plannedStartAt"),
                        "plannedEndAt", taken.<String>path("plannedEndAt"),
                        "version", original.<Integer>path("version")))
                .put("/api/v1/trips/" + second)
                .then()
                .statusCode(409)
                .body("code", equalTo("WARNINGS_NOT_ACKNOWLEDGED"));
        as(dispatcher)
                .get("/api/v1/trips/" + second)
                .then()
                .body("plannedStartAt", equalTo(original.<String>path("plannedStartAt")));
    }

    @Test
    void cancellingARunningTripIsLateAndTellsTheDriver() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver, vehicle());
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/dispatch")
                .then()
                .statusCode(200);
        setTripStatus(trip, "IN_PROGRESS");

        cancel(dispatcher, trip, "NO_VEHICLE").then().statusCode(200);

        assertThat(jdbc.sql("select late_cancel from dispatch.trips where id = :id")
                        .param("id", UUID.fromString(trip))
                        .query(Boolean.class)
                        .single())
                .isTrue();
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(jdbc.sql("select count(*) from notification.notifications"
                                        + " where user_id = :user and ref_id = :trip and type = 'TRIP_CANCELLED'")
                                .param("user", driver.session().userId())
                                .param("trip", UUID.fromString(trip))
                                .query(Long.class)
                                .single())
                        .isOne());
    }

    /** Đ-60 (DEC-07): còn hàng trên xe thì cảnh báo trước, xác nhận rồi mới huỷ; mỗi đơn đã lên hàng một việc. */
    @Test
    void DEC07_cancellingATripWithCargoNeedsAcknowledgementAndOpensOneItemPerLoadedOrder() {
        var dispatcher = login("DISPATCHER");
        String loaded = order(dispatcher, customer());
        String notYet = order(dispatcher, customer());
        String trip = createTrip(dispatcher, loaded, notYet);
        setTripStatus(trip, "IN_PROGRESS");
        pickUp(loaded);

        cancel(dispatcher, trip, "NO_VEHICLE")
                .then()
                .statusCode(409)
                .body("code", equalTo("WARNINGS_NOT_ACKNOWLEDGED"))
                .body("warnings.size()", equalTo(1))
                .body("warnings[0].code", equalTo("CARGO_ON_BOARD"));
        assertThat(orderItems(loaded)).isZero();

        cancelWithCargo(dispatcher, trip).then().statusCode(200).body("status", equalTo("CANCELLED"));

        assertThat(orderItems(loaded)).isOne();
        assertThat(orderItems(notYet)).isZero();
        assertThat(jdbc.sql("select count(*) from audit.audit_log where action = 'TRIP_CANCELLED' and entity_id = :id"
                                + " and after::text like '%loadedOrderIds%'")
                        .param("id", UUID.fromString(trip))
                        .query(Long.class)
                        .single())
                .isOne();
    }

    /** Hàng của chuyến nhận chuyển xe còn nằm trên xe hỏng, dù chuyến mới còn là bản nháp. */
    @Test
    void DEC07_cancellingTheDraftOfATransferAlsoWarns() {
        var dispatcher = login("DISPATCHER");
        String loaded = order(dispatcher, customer());
        String trip = createTrip(dispatcher, loaded);
        assign(dispatcher, trip, driver(), vehicle());
        setTripStatus(trip, "IN_PROGRESS");
        pickUp(loaded);
        String draft = as(dispatcher)
                .body(Map.of(
                        "reasonCode", "BREAKDOWN", "reasonNote", "Hỏng máy", "version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/transfer")
                .then()
                .statusCode(200)
                .extract()
                .path("newTrip.id");

        cancel(dispatcher, draft, "NO_VEHICLE")
                .then()
                .statusCode(409)
                .body("warnings[0].code", equalTo("CARGO_ON_BOARD"));
        cancelWithCargo(dispatcher, draft).then().statusCode(200);

        assertThat(orderItems(loaded)).isOne();
    }

    private void pickUp(String order) {
        jdbc.sql("update dispatch.stop_tasks set status = 'DONE' where order_id = :order and order_point_id in"
                        + " (select id from ordering.order_points where order_id = :order and type = 'PICKUP')")
                .param("order", UUID.fromString(order))
                .update();
    }

    private Response cancelWithCargo(Session dispatcher, String trip) {
        return as(dispatcher)
                .body(Map.of(
                        "reasonCode",
                        "NO_VEHICLE",
                        "acknowledgedWarnings",
                        List.of("CARGO_ON_BOARD"),
                        "version",
                        tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/cancel");
    }

    private long orderItems(String order) {
        return jdbc.sql("select count(*) from dispatch.work_items where order_id = :id and type = 'STOP_ISSUE'")
                .param("id", UUID.fromString(order))
                .query(Long.class)
                .single();
    }

    @Test
    void transferredTripCannotBeCancelled() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        setTripStatus(trip, "TRANSFERRED");

        cancel(dispatcher, trip, "NO_VEHICLE").then().statusCode(409);
    }

    @Test
    void finishedWorkCannotBeRemovedAndReachedStopsKeepTheirPlace() {
        var dispatcher = login("DISPATCHER");
        String first = order(dispatcher, customer());
        String second = order(dispatcher, customer());
        String trip = createTrip(dispatcher, first, second);
        List<String> stops = new ArrayList<>(
                as(dispatcher).get("/api/v1/trips/" + trip).then().extract().path("stops.id"));
        jdbc.sql("update dispatch.stop_tasks set status = 'DONE' where order_id = :id")
                .param("id", UUID.fromString(first))
                .update();
        jdbc.sql("update dispatch.stops set status = 'ARRIVED' where id = :id")
                .param("id", UUID.fromString(stops.getFirst()))
                .update();

        update(dispatcher, trip, List.of(second), null, List.of()).then().statusCode(409);
        Collections.reverse(stops);
        update(dispatcher, trip, List.of(first, second), stops, List.of())
                .then()
                .statusCode(409);
    }

    private void setTripStatus(String trip, String status) {
        jdbc.sql("update dispatch.trips set status = :status where id = :id")
                .param("status", status)
                .param("id", UUID.fromString(trip))
                .update();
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
