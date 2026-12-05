package vn.anlogistics.tms.execution;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

import io.restassured.http.ContentType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;

class DriverEventsBatchIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    private String loginAsDriver() {
        return given().contentType(ContentType.JSON)
                .body(Map.of(
                        "phone", "+84901000005",
                        "password", "AnLog!2026#Test",
                        "client", "DRIVER_PWA"))
                .post("/api/v1/auth/login")
                .then()
                .statusCode(200)
                .extract()
                .cookie("TMS_SESSION");
    }

    @Test
    void BR15_duplicateEventIdReturnsDuplicateAndIsStoredOnce() {
        String session = loginAsDriver();
        UUID deviceId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        var body = Map.of(
                "deviceId",
                deviceId.toString(),
                "events",
                List.of(Map.of(
                        "eventId", eventId.toString(),
                        "type", "SHIFT_ENDED",
                        "deviceTime", Instant.now().toString(),
                        "appVersion", "1.0.0",
                        "payload", Map.of())));

        given().cookie("TMS_SESSION", session)
                .header("X-App-Version", "1.0.0")
                .contentType(ContentType.JSON)
                .body(body)
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].eventId", equalTo(eventId.toString()))
                .body("results[0].result", equalTo("APPLIED"))
                .body("serverTime", notNullValue());

        given().cookie("TMS_SESSION", session)
                .header("X-App-Version", "1.0.0")
                .contentType(ContentType.JSON)
                .body(body)
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("DUPLICATE"));

        Integer count = jdbc.sql("select count(*) from execution.driver_events where id = :id")
                .param("id", eventId)
                .query(Integer.class)
                .single();
        assertThat(count).isEqualTo(1);
    }

    @Test
    void BR17_clockSkewAddsFlag() {
        String session = loginAsDriver();
        UUID deviceId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        var body = Map.of(
                "deviceId",
                deviceId.toString(),
                "events",
                List.of(Map.of(
                        "eventId", eventId.toString(),
                        "type", "SHIFT_ENDED",
                        "deviceTime", Instant.now().minusSeconds(3600).toString(),
                        "appVersion", "1.0.0",
                        "payload", Map.of())));

        given().cookie("TMS_SESSION", session)
                .header("X-App-Version", "1.0.0")
                .contentType(ContentType.JSON)
                .body(body)
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("APPLIED_WITH_FLAGS"))
                .body("results[0].flags", hasItem("clock_skew"));
    }

    @Test
    void outdatedAppVersionReturns426WithResultsAndStillPersistsEvents() {
        String session = loginAsDriver();
        UUID deviceId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        var body = Map.of(
                "deviceId",
                deviceId.toString(),
                "events",
                List.of(Map.of(
                        "eventId", eventId.toString(),
                        "type", "SHIFT_ENDED",
                        "deviceTime", Instant.now().toString(),
                        "appVersion", "0.1.0",
                        "payload", Map.of())));

        given().cookie("TMS_SESSION", session)
                .header("X-App-Version", "0.1.0")
                .contentType(ContentType.JSON)
                .body(body)
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(426)
                .body("code", equalTo("APP_VERSION_UNSUPPORTED"))
                .body("results[0].eventId", equalTo(eventId.toString()))
                .body("results[0].result", equalTo("APPLIED"))
                .body("serverTime", notNullValue());

        Integer count = jdbc.sql("select count(*) from execution.driver_events where id = :id")
                .param("id", eventId)
                .query(Integer.class)
                .single();
        assertThat(count).isEqualTo(1);
    }
}
