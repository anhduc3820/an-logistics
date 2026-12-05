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
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;

class DriverEventsBatchIT extends IntegrationTestBase {

    private static final String TEST_PASSWORD = "AnLog!2026#Test";

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    PolicyReloader reloader;

    private record DriverSession(String sessionCookie, String xsrfToken) {}

    private static DriverSession cachedSession;

    private DriverSession loginAsDriver() {
        if (cachedSession != null) {
            return cachedSession;
        }
        var company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        var account = TestAccounts.createWithPassword(
                jdbc, reloader, company, passwordEncoder.encode(TEST_PASSWORD), "DRIVER");
        var response = given().port(port)
                .contentType(ContentType.JSON)
                .body(Map.of("phone", account.phone(), "password", TEST_PASSWORD, "client", "DRIVER_PWA"))
                .post("/api/v1/auth/login")
                .then()
                .statusCode(200)
                .extract();
        String session = response.cookie("SESSION");
        String xsrf = response.cookie("XSRF-TOKEN");
        if (xsrf == null) {
            xsrf = given().port(port)
                    .cookie("SESSION", session)
                    .get("/api/v1/me")
                    .then()
                    .statusCode(200)
                    .extract()
                    .cookie("XSRF-TOKEN");
        }
        cachedSession = new DriverSession(session, xsrf == null ? "" : xsrf);
        return cachedSession;
    }

    @Test
    void BR15_duplicateEventIdReturnsDuplicateAndIsStoredOnce() {
        var session = loginAsDriver();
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

        given().port(port)
                .cookie("SESSION", session.sessionCookie())
                .cookie("XSRF-TOKEN", session.xsrfToken())
                .header("X-XSRF-TOKEN", session.xsrfToken())
                .header("X-App-Version", "1.0.0")
                .contentType(ContentType.JSON)
                .body(body)
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].eventId", equalTo(eventId.toString()))
                .body("results[0].result", equalTo("APPLIED"))
                .body("serverTime", notNullValue());

        given().port(port)
                .cookie("SESSION", session.sessionCookie())
                .cookie("XSRF-TOKEN", session.xsrfToken())
                .header("X-XSRF-TOKEN", session.xsrfToken())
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
        var session = loginAsDriver();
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

        given().port(port)
                .cookie("SESSION", session.sessionCookie())
                .cookie("XSRF-TOKEN", session.xsrfToken())
                .header("X-XSRF-TOKEN", session.xsrfToken())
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
        var session = loginAsDriver();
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

        given().port(port)
                .cookie("SESSION", session.sessionCookie())
                .cookie("XSRF-TOKEN", session.xsrfToken())
                .header("X-XSRF-TOKEN", session.xsrfToken())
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
