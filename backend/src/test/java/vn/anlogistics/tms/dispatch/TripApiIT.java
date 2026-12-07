package vn.anlogistics.tms.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** Lõi chuyến trên PostGIS thật: tạo, gán (P09-T01d). */
class TripApiIT extends TripScenario {

    @Test
    void createsDraftTripAndOrderBecomesAssigned() {
        var dispatcher = login("DISPATCHER");
        String order = order(dispatcher, customer());

        as(dispatcher)
                .body(Map.of("orderIds", List.of(order)))
                .post("/api/v1/trips")
                .then()
                .statusCode(201)
                .body("code", startsWith("CX-"))
                .body("status", equalTo("DRAFT"))
                .body("stops", hasSize(2))
                .body("stops[0].addressText", equalTo("Kho Long Hậu"));

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() ->
                        as(dispatcher).get("/api/v1/orders/" + order).then().body("order.status", equalTo("ASSIGNED")));
    }

    @Test
    void onePointCannotBeOnTwoTrips() {
        var dispatcher = login("DISPATCHER");
        String order = order(dispatcher, customer());
        createTrip(dispatcher, order);

        as(dispatcher)
                .body(Map.of("orderIds", List.of(order)))
                .post("/api/v1/trips")
                .then()
                .statusCode(422)
                .body("errors[0].code", equalTo("ORDER_NOT_ASSIGNABLE"));
    }

    @Test
    void BR03_blocksAssigningSplitParentOrder() {
        var dispatcher = login("DISPATCHER");
        String order = order(dispatcher, customer());
        as(dispatcher)
                .body(Map.of("children", List.of(Map.of("weightKg", 600), Map.of("weightKg", 400))))
                .post("/api/v1/orders/" + order + "/split")
                .then()
                .statusCode(201);

        as(dispatcher)
                .body(Map.of("orderIds", List.of(order)))
                .post("/api/v1/trips")
                .then()
                .statusCode(422)
                .body("errors[0].code", equalTo("ORDER_NOT_ASSIGNABLE"));
    }

    @Test
    void assignCopiesDriverUserAndBumpsWaybillVersion() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = createTrip(dispatcher, order(dispatcher, customer()));

        assign(dispatcher, trip, driver, vehicle());

        var row = jdbc.sql("select driver_user_id, waybill_version from dispatch.trips where id = :id")
                .param("id", UUID.fromString(trip))
                .query()
                .singleRow();
        assertThat(row.get("driver_user_id")).isEqualTo(driver.session().userId());
        assertThat(row.get("waybill_version")).isEqualTo(2);
    }
}
