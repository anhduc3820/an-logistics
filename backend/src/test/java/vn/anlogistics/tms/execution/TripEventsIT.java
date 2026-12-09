package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** Nhận, từ chối chuyến qua {@code events:batch} (P09-T03, BR-29, BR-16). */
class TripEventsIT extends TripScenario {

    @Test
    void acceptMovesTripToAccepted() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = dispatched(dispatcher, driver);

        send(driver, trip, "TRIP_ACCEPTED", Map.of()).then().body("results[0].result", equalTo("APPLIED"));

        as(dispatcher).get("/api/v1/trips/" + trip).then().body("status", equalTo("ACCEPTED"));
    }

    @Test
    void BR29_rejectReturnsTripToDraftAndUnassignsDriver() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = dispatched(dispatcher, driver);

        send(driver, trip, "TRIP_REJECTED", Map.of("reasonCode", "HEALTH"))
                .then()
                .body("results[0].result", equalTo("APPLIED"));

        as(dispatcher)
                .get("/api/v1/trips/" + trip)
                .then()
                .body("status", equalTo("DRAFT"))
                .body("driverId", equalTo(null));
    }

    @Test
    void BR16_acceptAfterRecallIsConflictAndStored() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = dispatched(dispatcher, driver);
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/recall")
                .then()
                .statusCode(200);

        send(driver, trip, "TRIP_ACCEPTED", Map.of()).then().body("results[0].result", equalTo("CONFLICT"));

        assertThat(jdbc.sql("select count(*) from execution.driver_events where trip_id = :id")
                        .param("id", UUID.fromString(trip))
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void BR16_conflictCreatesSyncConflictWorkItemAndKeepsTheEvent() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = dispatched(dispatcher, driver);
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/recall")
                .then()
                .statusCode(200);

        send(driver, trip, "TRIP_ACCEPTED", Map.of()).then().body("results[0].result", equalTo("CONFLICT"));

        org.awaitility.Awaitility.await()
                .atMost(java.time.Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(jdbc.sql(
                                        "select count(*) from dispatch.work_items where type = 'SYNC_CONFLICT' and trip_id = :id")
                                .param("id", UUID.fromString(trip))
                                .query(Integer.class)
                                .single())
                        .isEqualTo(1));
    }

    @Test
    void BR16_driverEventNeverUpdatedOrDeleted() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = dispatched(dispatcher, driver);
        send(driver, trip, "TRIP_SEEN", Map.of()).then().body("results[0].result", equalTo("APPLIED"));
        var tripId = UUID.fromString(trip);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> jdbc.sql("update execution.driver_events set result = 'APPLIED' where trip_id = :id")
                                .param("id", tripId)
                                .update())
                // tms_app đã bị thu hồi quyền UPDATE (V202612060900), nên chặn ngay ở quyền chứ chưa tới trigger
                .rootCause()
                .hasMessageMatching("(?s).*(append-only|permission denied).*");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> jdbc.sql("delete from execution.driver_events where trip_id = :id")
                                .param("id", tripId)
                                .update())
                .rootCause()
                .hasMessageMatching("(?s).*(append-only|permission denied).*");
    }

    @Test
    void tripSeenRecordsFirstSeenOnce() {
        var driver = driver();
        String trip = dispatched(login("DISPATCHER"), driver);

        send(driver, trip, "TRIP_SEEN", Map.of()).then().body("results[0].result", equalTo("APPLIED"));

        assertThat(jdbc.sql("select first_seen_at is not null from dispatch.trips where id = :id")
                        .param("id", UUID.fromString(trip))
                        .query(Boolean.class)
                        .single())
                .isTrue();
    }

    @Test
    void BR16_eventAfterDriverReplacedIsConflict() {
        var dispatcher = login("DISPATCHER");
        var first = driver();
        String trip = dispatched(dispatcher, first);
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/recall")
                .then()
                .statusCode(200);
        assign(dispatcher, trip, driver(), vehicle());

        send(first, trip, "TRIP_ACCEPTED", Map.of()).then().body("results[0].result", equalTo("CONFLICT"));
    }

    @Test
    void BR19_neverAssignedDriverIsRejected() {
        String trip = dispatched(login("DISPATCHER"), driver());

        send(driver(), trip, "TRIP_ACCEPTED", Map.of()).then().body("results[0].result", equalTo("REJECTED"));
    }

    private String dispatched(Session dispatcher, Driver driver) {
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver, vehicle());
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/dispatch")
                .then()
                .statusCode(200);
        return trip;
    }

    private io.restassured.response.Response send(
            Driver driver, String trip, String type, Map<String, Object> payload) {
        return as(driver.session())
                .body(Map.of(
                        "deviceId", UUID.randomUUID().toString(),
                        "events",
                                List.of(Map.of(
                                        "eventId", UUID.randomUUID().toString(),
                                        "type", type,
                                        "tripId", trip,
                                        "deviceTime", Instant.now().toString(),
                                        "payload", payload))))
                .post("/api/v1/driver/events:batch");
    }
}
