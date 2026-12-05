package vn.anlogistics.tms.execution;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import io.restassured.http.ContentType;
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

class DriverBootstrapIT extends IntegrationTestBase {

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
    void bootstrapReturnsSettingsReasonCodesAndConsentStatus() {
        var session = loginAsDriver();

        given().port(port)
                .cookie("SESSION", session.sessionCookie())
                .header("X-App-Version", "1.0.0")
                .get("/api/v1/driver/bootstrap")
                .then()
                .statusCode(200)
                .body("settings.driverMinAppVersion", notNullValue())
                .body("settings.syncPendingWarnMin", notNullValue())
                .body("reasonCodes", notNullValue())
                .body("consent.active", notNullValue())
                .body("serverTime", notNullValue());
    }

    @Test
    void bootstrapReturns426WhenAppVersionOutdated() {
        var session = loginAsDriver();

        given().port(port)
                .cookie("SESSION", session.sessionCookie())
                .header("X-App-Version", "0.1.0")
                .get("/api/v1/driver/bootstrap")
                .then()
                .statusCode(426)
                .body("code", equalTo("APP_VERSION_UNSUPPORTED"));
    }

    @Test
    void clientLogsAcceptsBatchAndRateLimits() {
        var session = loginAsDriver();
        UUID deviceId = UUID.randomUUID();
        var payload = Map.of(
                "deviceId",
                deviceId.toString(),
                "entries",
                List.of(Map.of(
                        "level", "WARN",
                        "code", "STORAGE_PERSIST_DENIED",
                        "message", "Trình duyệt từ chối lưu bền")));

        for (int i = 0; i < 10; i++) {
            given().port(port)
                    .cookie("SESSION", session.sessionCookie())
                    .cookie("XSRF-TOKEN", session.xsrfToken())
                    .header("X-XSRF-TOKEN", session.xsrfToken())
                    .header("X-App-Version", "1.0.0")
                    .contentType(ContentType.JSON)
                    .body(payload)
                    .post("/api/v1/driver/client-logs")
                    .then()
                    .statusCode(202);
        }

        given().port(port)
                .cookie("SESSION", session.sessionCookie())
                .cookie("XSRF-TOKEN", session.xsrfToken())
                .header("X-XSRF-TOKEN", session.xsrfToken())
                .header("X-App-Version", "1.0.0")
                .contentType(ContentType.JSON)
                .body(payload)
                .post("/api/v1/driver/client-logs")
                .then()
                .statusCode(429)
                .body("code", equalTo("RATE_LIMITED"));
    }
}
