package vn.anlogistics.tms.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;

import io.restassured.response.Response;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** Chuyến xe thuê ngoài (P14-T02, DSP-05). */
class OutsourcedTripIT extends TripScenario {

    @Test
    void outsourcedTripNeedsNoDriverAccountAndStartsOnDispatch() {
        var dispatcher = login("DISPATCHER");
        String order = order(dispatcher, customer());
        String trip = createOutsourcedTrip(dispatcher, carrier(), order);

        as(dispatcher)
                .get("/api/v1/trips/" + trip)
                .then()
                .body("kind", equalTo("OUTSOURCED"))
                .body("status", equalTo("DRAFT"))
                .body("driverId", nullValue())
                .body("outsource.carrierPlate", equalTo("51C-999.99"))
                .body("outsource.driverName", equalTo("Bác Năm"));

        act(dispatcher, trip, "dispatch").then().statusCode(200).body("status", equalTo("IN_PROGRESS"));

        var row = jdbc.sql("""
                        select started_at, driver_id, driver_user_id, vehicle_id from dispatch.trips where id = :id""").param("id", UUID.fromString(trip)).query().singleRow();
        assertThat(row.get("started_at")).isNotNull();
        assertThat(row.get("driver_id")).isNull();
        assertThat(row.get("driver_user_id")).isNull();
        assertThat(row.get("vehicle_id")).isNull();
        // yêu cầu bằng chứng vẫn được chép vào việc như chuyến xe công ty (Đ-24)
        assertThat(jdbc.sql("""
                        select max(t.required_photos) from dispatch.stop_tasks t
                        join dispatch.stops s on s.id = t.stop_id where s.trip_id = :id""")
                        .param("id", UUID.fromString(trip))
                        .query(Integer.class)
                        .single())
                .isEqualTo(2);
        await().atMost(Duration.ofSeconds(10))
                .until(() -> jdbc.sql("select status from ordering.orders where id = :id")
                        .param("id", UUID.fromString(order))
                        .query(String.class)
                        .single()
                        .equals("IN_PROGRESS"));
    }

    @Test
    void outsourcedTripCannotBeAssignedOrAccepted() {
        var dispatcher = login("DISPATCHER");
        String trip = createOutsourcedTrip(dispatcher, carrier(), order(dispatcher, customer()));
        var driver = driver();

        as(dispatcher)
                .body(Map.of(
                        "vehicleId", vehicle().toString(),
                        "driverId", driver.driverId().toString(),
                        "version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/assign")
                .then()
                .statusCode(409)
                .body("code", equalTo("INVALID_STATE_TRANSITION"));
        act(dispatcher, trip, "recall").then().statusCode(409);
    }

    @Test
    void outsourcedTripRequiresPlateDriverNameAndKnownCarrier() {
        var dispatcher = login("DISPATCHER");
        String order = order(dispatcher, customer());

        create(
                        dispatcher,
                        order,
                        Map.of("carrierId", UUID.randomUUID().toString(), "carrierPlate", " ", "driverName", ""))
                .then()
                .statusCode(422)
                .body("errors.field", hasItem("outsource.carrierId"))
                .body("errors.field", hasItem("outsource.carrierPlate"))
                .body("errors.field", hasItem("outsource.driverName"));
        as(dispatcher)
                .body(Map.of("orderIds", List.of(order), "kind", "OUTSOURCED"))
                .post("/api/v1/trips")
                .then()
                .statusCode(422)
                .body("errors[0].code", equalTo("OUTSOURCE_REQUIRED"));
    }

    @Test
    void carrierDetailsCanChangeOnlyWhileDraft() {
        var dispatcher = login("DISPATCHER");
        UUID carrier = carrier();
        String order = order(dispatcher, customer());
        String trip = createOutsourcedTrip(dispatcher, carrier, order);

        update(dispatcher, trip, order, carrier, "60C-111.11")
                .then()
                .statusCode(200)
                .body("outsource.carrierPlate", equalTo("60C-111.11"));
        act(dispatcher, trip, "dispatch").then().statusCode(200);
        update(dispatcher, trip, order, carrier, "60C-222.22").then().statusCode(409);
    }

    private Response create(Session dispatcher, String order, Map<String, Object> outsource) {
        return as(dispatcher)
                .body(Map.of("orderIds", List.of(order), "kind", "OUTSOURCED", "outsource", outsource))
                .post("/api/v1/trips");
    }

    private Response update(Session dispatcher, String trip, String order, UUID carrier, String plate) {
        return as(dispatcher)
                .body(Map.of(
                        "orderIds", List.of(order),
                        "outsource", outsource(carrier, plate),
                        "version", tripVersion(dispatcher, trip)))
                .put("/api/v1/trips/" + trip);
    }

    private Response act(Session dispatcher, String tripId, String verb) {
        return as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/" + verb);
    }
}
