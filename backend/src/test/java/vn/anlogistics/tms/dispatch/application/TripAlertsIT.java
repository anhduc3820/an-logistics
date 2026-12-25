package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.TripScenario;

/** Cảnh báo cho điều phối trên PostGIS thật (BR-08, BR-29; Đ-74). */
class TripAlertsIT extends TripScenario {

    @Autowired
    private TripAlerts alerts;

    @Autowired
    private PlatformTransactionManager transactions;

    /** TC-302-I1 */
    @Test
    void BR29_unacceptedTripHasOneItemUntilItIsAccepted() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = dispatched(dispatcher, driver);
        seen(trip);
        plan(trip, Duration.ofMinutes(90), Duration.ofHours(5));
        refresh();
        assertThat(items(trip, "TRIP_NOT_ACCEPTED")).isEmpty();

        plan(trip, Duration.ofMinutes(50), Duration.ofHours(5));
        refresh();
        refresh();
        assertThat(items(trip, "TRIP_NOT_ACCEPTED")).containsExactly("OPEN");

        send(driver, "TRIP_ACCEPTED", trip);
        refresh();
        assertThat(items(trip, "TRIP_NOT_ACCEPTED")).containsExactly("CLOSED");
        assertThat(items(trip, "TRIP_NOT_STARTED")).isEmpty();

        plan(trip, Duration.ofMinutes(-20), Duration.ofHours(5));
        refresh();
        assertThat(items(trip, "TRIP_NOT_STARTED")).containsExactly("OPEN");
        jdbc.sql("update dispatch.trips set status = 'IN_PROGRESS' where id = :id")
                .param("id", UUID.fromString(trip))
                .update();
        refresh();
        assertThat(items(trip, "TRIP_NOT_STARTED")).containsExactly("CLOSED");
    }

    @Test
    void BR29_itemClosedByHandIsOpenedAgainOnlyForTheNextDispatch() {
        var dispatcher = login("DISPATCHER");
        String trip = dispatched(dispatcher, driver());
        seen(trip);
        plan(trip, Duration.ofMinutes(50), Duration.ofHours(5));
        refresh();
        String item = jdbc.sql("select id::text from dispatch.work_items where trip_id = :id")
                .param("id", UUID.fromString(trip))
                .query(String.class)
                .single();
        as(dispatcher)
                .body(Map.of("resolutionNote", "Đã gọi", "version", 0))
                .post("/api/v1/work-items/" + item + "/close")
                .then()
                .statusCode(200);
        refresh();
        assertThat(items(trip, "TRIP_NOT_ACCEPTED")).containsExactly("CLOSED");

        jdbc.sql("update dispatch.trips set dispatched_at = :now where id = :id")
                .param("now", Timestamp.from(Instant.now()))
                .param("id", UUID.fromString(trip))
                .update();
        refresh(Instant.now().plus(Duration.ofMinutes(16)));
        assertThat(items(trip, "TRIP_NOT_ACCEPTED")).containsExactlyInAnyOrder("CLOSED", "OPEN");
    }

    @Test
    void BR29_unseenTripGetsNoSecondAlert() {
        var dispatcher = login("DISPATCHER");
        String trip = dispatched(dispatcher, driver());
        plan(trip, Duration.ofMinutes(50), Duration.ofHours(5));
        refresh();
        assertThat(items(trip, "TRIP_NOT_ACCEPTED")).isEmpty();
    }

    /** TC-303-I1 */
    @Test
    void BR29_lateStopHasOneItemUntilTheVehicleArrives() {
        var dispatcher = login("DISPATCHER");
        String order = order(dispatcher, customer());
        String trip = dispatched(dispatcher, driver(), order);
        seen(trip);
        jdbc.sql("""
                        update ordering.order_points set window_from = :from, window_to = :to
                        where order_id = :id and type = 'PICKUP'""")
                .param("from", Timestamp.from(Instant.now().minus(Duration.ofHours(1))))
                .param("to", Timestamp.from(Instant.now().plus(Duration.ofMinutes(20))))
                .param("id", UUID.fromString(order))
                .update();
        refresh();
        refresh();
        assertThat(items(trip, "STOP_LATE")).containsExactly("OPEN");

        jdbc.sql("update dispatch.stops set status = 'ARRIVED', arrived_at = :now where trip_id = :id and seq = 1")
                .param("now", Timestamp.from(Instant.now()))
                .param("id", UUID.fromString(trip))
                .update();
        refresh();
        assertThat(items(trip, "STOP_LATE")).containsExactly("CLOSED");
    }

    /** TC-304-I1 */
    @Test
    void BR08_suspendedDriverWithAnOpenTripGivesOneItem() {
        var admin = login("ADMIN");
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        var idle = driver();
        String trip = dispatched(dispatcher, driver);

        suspend(admin, idle);
        suspend(admin, driver);
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(
                        () -> assertThat(items(trip, "DRIVER_UNAVAILABLE")).containsExactly("OPEN"));
        assertThat(jdbc.sql("""
                                select count(*) from dispatch.work_items
                                where type = 'DRIVER_UNAVAILABLE' and driver_user_id = :user""")
                        .param("user", idle.session().userId())
                        .query(Integer.class)
                        .single())
                .isZero();
    }

    private void suspend(Session admin, Driver driver) {
        as(admin)
                .body(Map.of("status", "SUSPENDED", "archived", false, "version", 0))
                .put("/api/v1/drivers/" + driver.driverId())
                .then()
                .statusCode(200)
                .body("status", equalTo("SUSPENDED"));
    }

    private String dispatched(Session dispatcher, Driver driver) {
        return dispatched(dispatcher, driver, order(dispatcher, customer()));
    }

    private String dispatched(Session dispatcher, Driver driver, String order) {
        String trip = createTrip(dispatcher, order);
        assign(dispatcher, trip, driver, vehicle());
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/dispatch")
                .then()
                .statusCode(200);
        // gửi từ một giờ trước để không vướng khoảng chờ mở xem
        jdbc.sql("update dispatch.trips set dispatched_at = :at where id = :id")
                .param("at", Timestamp.from(Instant.now().minus(Duration.ofHours(1))))
                .param("id", UUID.fromString(trip))
                .update();
        return trip;
    }

    private void seen(String trip) {
        jdbc.sql("update dispatch.trips set first_seen_at = :now where id = :id")
                .param("now", Timestamp.from(Instant.now()))
                .param("id", UUID.fromString(trip))
                .update();
    }

    private void plan(String trip, Duration startIn, Duration endIn) {
        jdbc.sql("update dispatch.trips set planned_start_at = :start, planned_end_at = :end where id = :id")
                .param("start", Timestamp.from(Instant.now().plus(startIn)))
                .param("end", Timestamp.from(Instant.now().plus(endIn)))
                .param("id", UUID.fromString(trip))
                .update();
    }

    private void send(Driver driver, String type, String trip) {
        as(driver.session())
                .body(Map.of(
                        "deviceId",
                        UUID.randomUUID(),
                        "events",
                        List.of(Map.of(
                                "eventId",
                                UUID.randomUUID(),
                                "type",
                                type,
                                "tripId",
                                trip,
                                "deviceTime",
                                Instant.now().toString(),
                                "payload",
                                Map.of()))))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("APPLIED"));
    }

    private void refresh() {
        refresh(Instant.now());
    }

    private void refresh(Instant now) {
        new TransactionTemplate(transactions).executeWithoutResult(status -> alerts.refresh(now));
    }

    private List<String> items(String trip, String type) {
        return jdbc.sql("select status from dispatch.work_items where trip_id = :id and type = :type")
                .param("id", UUID.fromString(trip))
                .param("type", type)
                .query(String.class)
                .list();
    }
}
