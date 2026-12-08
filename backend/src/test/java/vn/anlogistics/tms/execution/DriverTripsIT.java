package vn.anlogistics.tms.execution;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** {@code GET /driver/trips} và {@code /{id}} trên PostGIS thật (DRV-02, BR-19). */
class DriverTripsIT extends TripScenario {

    @Test
    void BR19_driverSeesOwnDispatchedTrip() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = dispatched(dispatcher, driver);

        as(driver.session())
                .get("/api/v1/driver/trips")
                .then()
                .statusCode(200)
                .body("visibleTripIds", contains(trip))
                .body("nextCursor", notNullValue())
                .body("trips[0].operator.name", notNullValue())
                .body("trips[0].vehiclePlate", notNullValue())
                .body("trips[0].driverName", notNullValue())
                .body("trips[0].orders[0].customerName", equalTo("Công ty Gạo Thử"))
                .body("trips[0].stops", hasSize(2))
                .body("trips[0].stops[1].tasks[0].type", equalTo("DELIVERY"))
                .body("trips[0].stops[1].tasks[0].contactPhone", equalTo("0901000001"))
                .body("trips[0].stops[1].tasks[0].signatureRequired", equalTo(true));
    }

    @Test
    void waybillCarriesContractCodeAndCatalogLocation() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        UUID customer = customer();
        UUID contract = contract(customer);
        UUID location = location();
        String order = as(dispatcher)
                .body(Map.of(
                        "type", "DELIVERY",
                        "customerId", customer.toString(),
                        "contractId", contract.toString(),
                        "sourceChannel", "PHONE",
                        "points",
                                List.of(
                                        Map.of("seq", 1, "type", "PICKUP", "locationId", location.toString()),
                                        Map.of(
                                                "seq",
                                                2,
                                                "type",
                                                "DELIVERY",
                                                "addressText",
                                                "Đại lý B",
                                                "lat",
                                                10.8,
                                                "lng",
                                                106.6))))
                .post("/api/v1/orders")
                .then()
                .statusCode(201)
                .extract()
                .path("order.id");
        String trip = createTrip(dispatcher, order);
        assign(dispatcher, trip, driver, vehicle());
        dispatch(dispatcher, trip);

        as(driver.session())
                .get("/api/v1/driver/trips/" + trip)
                .then()
                .statusCode(200)
                .body(
                        "orders[0].contractCode",
                        equalTo("HD-" + contract.toString().substring(0, 8)))
                .body("stops[0].addressText", equalTo("Kho danh mục"))
                .body("stops[0].geofenceRadiusM", equalTo(300));
    }

    @Test
    void BR19_otherDriverTripReturns404() {
        var dispatcher = login("DISPATCHER");
        String trip = dispatched(dispatcher, driver());
        var other = driver();

        as(other.session()).get("/api/v1/driver/trips/" + trip).then().statusCode(404);
        as(other.session()).get("/api/v1/driver/trips").then().body("visibleTripIds", empty());
    }

    @Test
    void BR19_draftTripHidden() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver, vehicle());

        as(driver.session()).get("/api/v1/driver/trips/" + trip).then().statusCode(404);
    }

    @Test
    void BR19_completedTripOlderThanHistoryHidden() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = dispatched(dispatcher, driver);
        complete(trip, Instant.now().minus(Duration.ofDays(6)));
        as(driver.session()).get("/api/v1/driver/trips/" + trip).then().statusCode(200);

        complete(trip, Instant.now().minus(Duration.ofDays(8)));
        as(driver.session()).get("/api/v1/driver/trips/" + trip).then().statusCode(404);
    }

    @Test
    void recalledTripLeavesVisibleTripIds() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = dispatched(dispatcher, driver);

        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/recall")
                .then()
                .statusCode(200);

        as(driver.session()).get("/api/v1/driver/trips").then().body("visibleTripIds", not(contains(trip)));
    }

    @Test
    void lateCommittedChangeIsStillReturned() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = dispatched(dispatcher, driver);
        String cursor = as(driver.session())
                .get("/api/v1/driver/trips")
                .then()
                .extract()
                .path("nextCursor");

        // giao dịch commit sau lần hỏi nhưng mang mốc giờ trước đó
        touchedAt(trip, Instant.ofEpochMilli(Long.parseLong(cursor)).minusSeconds(60));
        as(driver.session()).get("/api/v1/driver/trips?since=" + cursor).then().body("trips", hasSize(1));

        touchedAt(trip, Instant.ofEpochMilli(Long.parseLong(cursor)).minusSeconds(300));
        as(driver.session())
                .get("/api/v1/driver/trips?since=" + cursor)
                .then()
                .body("trips", empty())
                .body("visibleTripIds", contains(trip));
    }

    private String dispatched(Session dispatcher, Driver driver) {
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver, vehicle());
        dispatch(dispatcher, trip);
        return trip;
    }

    private void dispatch(Session dispatcher, String trip) {
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/dispatch")
                .then()
                .statusCode(200);
    }

    private void complete(String trip, Instant completedAt) {
        jdbc.sql("update dispatch.trips set status = 'COMPLETED', completed_at = :at where id = :id")
                .param("at", Timestamp.from(completedAt))
                .param("id", UUID.fromString(trip))
                .update();
    }

    private void touchedAt(String trip, Instant updatedAt) {
        jdbc.sql("update dispatch.trips set updated_at = :at where id = :id")
                .param("at", Timestamp.from(updatedAt))
                .param("id", UUID.fromString(trip))
                .update();
    }

    private UUID contract(UUID customer) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                        insert into masterdata.contracts (id, company_id, customer_id, code, valid_from)
                        values (:id, :company, :customer, :code, date '2026-01-01')""")
                .param("id", id)
                .param("company", company())
                .param("customer", customer)
                .param("code", "HD-" + id.toString().substring(0, 8))
                .update();
        return id;
    }

    private UUID location() {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                        insert into masterdata.locations (id, company_id, name, address_text, geo, geofence_radius_m)
                        values (:id, :company, 'Kho', 'Kho danh mục',
                            ST_SetSRID(ST_MakePoint(106.7, 10.77), 4326)::geography, 300)""").param("id", id).param("company", company()).update();
        return id;
    }
}
