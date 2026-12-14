package vn.anlogistics.tms.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

import io.restassured.response.Response;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** Gán xe có ràng buộc (DSP-02: BR-07, BR-08, BR-09) trên PostGIS thật. */
class TripAssignmentIT extends TripScenario {

    @Test
    void BR07_assignRejectsOverCapacityWith422() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        UUID vehicle = vehicle();
        setPayload(vehicle, 500);

        assignRequest(dispatcher, trip, driver(), vehicle, List.of())
                .then()
                .statusCode(422)
                .body("code", equalTo("VEHICLE_NOT_ELIGIBLE"))
                .body("errors[0].field", equalTo("vehicleId"))
                .body("errors[0].code", equalTo("OVER_CAPACITY"));
    }

    @Test
    void BR07_assignRejectsVehicleWithoutInspection() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        UUID vehicle = vehicle();
        jdbc.sql("update fleet.compliance_documents set archived_at = now() where owner_id = :id"
                        + " and doc_type = 'INSPECTION'")
                .param("id", vehicle)
                .update();

        assignRequest(dispatcher, trip, driver(), vehicle, List.of())
                .then()
                .statusCode(422)
                .body("errors.code", hasItem("DOCUMENT_EXPIRED"));
    }

    @Test
    void BR08_assignRejectsExpiredLicense() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        var driver = driver();
        jdbc.sql("update fleet.compliance_documents set expires_on = :day where owner_id = :id")
                .param("day", LocalDate.of(2000, 1, 1))
                .param("id", driver.driverId())
                .update();

        assignRequest(dispatcher, trip, driver, vehicle(), List.of())
                .then()
                .statusCode(422)
                .body("code", equalTo("DRIVER_NOT_ELIGIBLE"))
                .body("errors[0].code", equalTo("LICENSE_EXPIRED"));
    }

    @Test
    void assignWithoutPlannedTimesIsRejected() {
        var dispatcher = login("DISPATCHER");
        String trip = as(dispatcher)
                .body(Map.of("orderIds", List.of(order(dispatcher, customer()))))
                .post("/api/v1/trips")
                .then()
                .statusCode(201)
                .extract()
                .path("id");

        assignRequest(dispatcher, trip, driver(), vehicle(), List.of())
                .then()
                .statusCode(422)
                .body("errors[0].code", equalTo("TRIP_TIME_REQUIRED"));
    }

    @Test
    void BR09_assignWithoutAcknowledgementWritesNothing() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        var driver = driver();
        putOnLeave(driver);
        long version = tripVersion(dispatcher, trip);

        assignRequest(dispatcher, trip, driver, vehicle(), List.of())
                .then()
                .statusCode(409)
                .body("code", equalTo("WARNINGS_NOT_ACKNOWLEDGED"))
                .body("warnings[0].code", equalTo("DRIVER_ON_LEAVE"));

        assertThat(tripVersion(dispatcher, trip)).isEqualTo(version);
        assertThat(acknowledged(trip)).isEmpty();
    }

    @Test
    void BR09_assignStoresAcknowledgedWarnings() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        var driver = driver();
        putOnLeave(driver);

        assignRequest(dispatcher, trip, driver, vehicle(), List.of("DRIVER_ON_LEAVE"))
                .then()
                .statusCode(200);

        assertThat(acknowledged(trip)).containsExactly("DRIVER_ON_LEAVE");
    }

    @Test
    void BR07_dispatchRejectsVehicleSentToMaintenanceAfterAssign() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        UUID vehicle = vehicle();
        assign(dispatcher, trip, driver(), vehicle);
        jdbc.sql("update fleet.vehicles set availability = 'MAINTENANCE' where id = :id")
                .param("id", vehicle)
                .update();

        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/dispatch")
                .then()
                .statusCode(422)
                .body("errors[0].code", equalTo("VEHICLE_UNAVAILABLE"));
    }

    @Test
    void eligibleListsCarryReasonsAndWarnings() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        UUID small = vehicle();
        setPayload(small, 500);
        var driver = driver();
        putOnLeave(driver);

        as(dispatcher)
                .get("/api/v1/trips/" + trip + "/eligible-vehicles")
                .then()
                .statusCode(200)
                .body("find { it.vehicleId == '" + small + "' }.reasons", hasItem("OVER_CAPACITY"));
        as(dispatcher)
                .get("/api/v1/trips/" + trip + "/eligible-drivers")
                .then()
                .statusCode(200)
                .body("find { it.driverId == '" + driver.driverId() + "' }.warnings", hasItem("DRIVER_ON_LEAVE"));
    }

    @Test
    void DSP02_defaultDriverListedFirst() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        driver();
        var preferred = driver();
        UUID vehicle = vehicle();
        setDefaultDriver(vehicle, preferred);

        as(dispatcher)
                .get("/api/v1/trips/" + trip + "/eligible-drivers?vehicleId=" + vehicle)
                .then()
                .statusCode(200)
                .body("[0].driverId", equalTo(preferred.driverId().toString()))
                .body("[0].defaultForVehicle", equalTo(true))
                .body("[1].defaultForVehicle", equalTo(false));
    }

    @Test
    void BR08_defaultDriverStillChecked() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        var preferred = driver();
        UUID vehicle = vehicle();
        setDefaultDriver(vehicle, preferred);
        jdbc.sql("update fleet.compliance_documents set expires_on = :day where owner_id = :id")
                .param("day", LocalDate.of(2000, 1, 1))
                .param("id", preferred.driverId())
                .update();

        as(dispatcher)
                .get("/api/v1/trips/" + trip + "/eligible-drivers?vehicleId=" + vehicle)
                .then()
                .statusCode(200)
                .body("[0].defaultForVehicle", equalTo(true))
                .body("[0].reasons", hasItem("LICENSE_EXPIRED"));
        assignRequest(dispatcher, trip, preferred, vehicle, List.of())
                .then()
                .statusCode(422)
                .body("code", equalTo("DRIVER_NOT_ELIGIBLE"));
    }

    private void setDefaultDriver(UUID vehicle, Driver driver) {
        jdbc.sql("update fleet.vehicles set default_driver_id = :driver where id = :id")
                .param("driver", driver.driverId())
                .param("id", vehicle)
                .update();
    }

    private Response assignRequest(
            Session dispatcher, String trip, Driver driver, UUID vehicle, List<String> acknowledged) {
        return as(dispatcher)
                .body(Map.of(
                        "vehicleId", vehicle.toString(),
                        "driverId", driver.driverId().toString(),
                        "acknowledgedWarnings", acknowledged,
                        "version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/assign");
    }

    private void setPayload(UUID vehicle, int kg) {
        jdbc.sql("update fleet.vehicles set payload_kg = :kg where id = :id")
                .param("kg", kg)
                .param("id", vehicle)
                .update();
    }

    private void putOnLeave(Driver driver) {
        jdbc.sql("""
                        insert into fleet.driver_leaves (company_id, driver_id, from_date, to_date)
                        values (:company, :driver, :from, :to)""")
                .param("company", company())
                .param("driver", driver.driverId())
                .param("from", LocalDate.of(2000, 1, 1))
                .param("to", LocalDate.of(2099, 1, 1))
                .update();
    }

    private List<String> acknowledged(String trip) {
        return jdbc.sql("""
                        select unnest(acknowledged_warnings) from dispatch.trip_assignments
                        where trip_id = :id""")
                .param("id", UUID.fromString(trip))
                .query(String.class)
                .list();
    }
}
