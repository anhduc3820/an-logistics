package vn.anlogistics.tms.notification;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.startsWith;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** Gửi chuyến thì tài xế có thông báo; chỉ đọc được của mình (P09-T04a). */
class NotificationApiIT extends TripScenario {

    @Test
    void dispatchNotifiesTheDriverAndOnlyTheyCanReadIt() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver, vehicle());
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/dispatch")
                .then()
                .statusCode(200);

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> as(driver.session())
                        .get("/api/v1/notifications?unreadOnly=true")
                        .then()
                        .statusCode(200)
                        .body("total", equalTo(1))
                        .body("items[0].type", equalTo("TRIP_DISPATCHED"))
                        .body("items[0].title", startsWith("Bạn có chuyến mới CX-"))
                        .body("items[0].refId", equalTo(trip)));
        String id = as(driver.session())
                .get("/api/v1/notifications")
                .then()
                .extract()
                .path("items[0].id");

        as(dispatcher).post("/api/v1/notifications/" + id + "/read").then().statusCode(404);
        as(driver.session())
                .post("/api/v1/notifications/" + id + "/read")
                .then()
                .statusCode(200)
                .body("readAt", notNullValue());
    }
}
