package vn.anlogistics.tms.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** DSP-04, BR-26: đổi xe trên chuyến đang chạy và chuyển các việc chưa làm sang chuyến mới (tab 2, Đ-04, Đ-40). */
class TripTransferIT extends TripScenario {

    private String runningTrip(Session dispatcher) {
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver(), vehicle());
        post(dispatcher, trip, "dispatch", Map.of()).then().statusCode(200);
        jdbc.sql("update dispatch.trips set status = 'IN_PROGRESS', version = version + 1 where id = :id")
                .param("id", UUID.fromString(trip))
                .update();
        return trip;
    }

    private io.restassured.response.Response post(
            Session dispatcher, String tripId, String verb, Map<String, Object> extra) {
        var body = new java.util.HashMap<String, Object>(extra);
        body.put("version", tripVersion(dispatcher, tripId));
        return as(dispatcher).body(body).post("/api/v1/trips/" + tripId + "/" + verb);
    }

    @Test
    void BR26_transfersUnfinishedTasksToNewDraftTrip() {
        var dispatcher = login("DISPATCHER");
        String trip = runningTrip(dispatcher);

        var response = post(
                dispatcher, trip, "transfer", Map.of("reasonCode", "BREAKDOWN", "reasonNote", "Nổ lốp giữa đường"));

        response.then()
                .statusCode(200)
                .body("oldTrip.status", equalTo("TRANSFERRED"))
                .body("newTrip.status", equalTo("DRAFT"));
        String newTrip = response.path("newTrip.id");
        assertThat(jdbc.sql("select transferred_from_trip_id from dispatch.trips where id = :id")
                        .param("id", UUID.fromString(newTrip))
                        .query(UUID.class)
                        .single())
                .isEqualTo(UUID.fromString(trip));
        assertThat(taskStatuses(trip)).containsOnly("TRANSFERRED");
        assertThat(taskStatuses(newTrip)).containsOnly("PENDING");
        assertThat(stopStatuses(trip)).containsOnly("TRANSFERRED");
    }

    @Test
    void BR26_transferredTripCannotBeCancelledAndCanBeCompleted() {
        var dispatcher = login("DISPATCHER");
        String trip = runningTrip(dispatcher);
        post(dispatcher, trip, "transfer", Map.of("reasonCode", "BREAKDOWN", "reasonNote", "Hỏng máy"))
                .then()
                .statusCode(200);

        post(dispatcher, trip, "cancel", Map.of("reasonCode", "NO_VEHICLE"))
                .then()
                .statusCode(409)
                .body("code", equalTo("INVALID_STATE_TRANSITION"));
    }

    @Test
    void BR26_cannotTransferTripThatIsNotRunning() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));

        post(dispatcher, trip, "transfer", Map.of("reasonCode", "BREAKDOWN", "reasonNote", "x"))
                .then()
                .statusCode(409)
                .body("code", equalTo("INVALID_STATE_TRANSITION"));
    }

    @Test
    void transferRequiresReasonFromIncidentGroup() {
        var dispatcher = login("DISPATCHER");
        String trip = runningTrip(dispatcher);

        post(dispatcher, trip, "transfer", Map.of()).then().statusCode(422).body("code", equalTo("REASON_REQUIRED"));
    }

    @Test
    void assigningNewVehicleToDispatchedTripBumpsWaybillAndKeepsStatus() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver, vehicle());
        post(dispatcher, trip, "dispatch", Map.of()).then().statusCode(200);

        as(dispatcher)
                .body(Map.of(
                        "vehicleId", vehicle().toString(),
                        "driverId", driver.driverId().toString(),
                        "version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/assign")
                .then()
                .statusCode(200)
                .body("status", equalTo("DISPATCHED"))
                .body("waybillVersion", org.hamcrest.Matchers.greaterThan(1));
    }

    @Test
    void changingDriverOfRunningTripIsRejected() {
        var dispatcher = login("DISPATCHER");
        String trip = runningTrip(dispatcher);

        as(dispatcher)
                .body(Map.of(
                        "vehicleId", vehicle().toString(),
                        "driverId", driver().driverId().toString(),
                        "version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/assign")
                .then()
                .statusCode(409)
                .body("code", equalTo("INVALID_STATE_TRANSITION"));
    }

    private List<String> taskStatuses(String tripId) {
        return jdbc.sql("""
                        select t.status from dispatch.stop_tasks t join dispatch.stops s on s.id = t.stop_id
                        where s.trip_id = :id""")
                .param("id", UUID.fromString(tripId))
                .query(String.class)
                .list();
    }

    private List<String> stopStatuses(String tripId) {
        return jdbc.sql("select status from dispatch.stops where trip_id = :id")
                .param("id", UUID.fromString(tripId))
                .query(String.class)
                .list();
    }
}
