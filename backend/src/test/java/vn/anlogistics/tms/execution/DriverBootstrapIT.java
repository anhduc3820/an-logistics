package vn.anlogistics.tms.execution;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import io.restassured.http.ContentType;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.IntegrationTestBase;

class DriverBootstrapIT extends IntegrationTestBase {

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
    void bootstrapReturnsSettingsReasonCodesAndConsentStatus() {
        String session = loginAsDriver();

        given().cookie("TMS_SESSION", session)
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
        String session = loginAsDriver();

        given().cookie("TMS_SESSION", session)
                .header("X-App-Version", "0.1.0")
                .get("/api/v1/driver/bootstrap")
                .then()
                .statusCode(426)
                .body("code", equalTo("APP_VERSION_UNSUPPORTED"));
    }

    @Test
    void clientLogsAcceptsBatchAndRateLimits() {
        String session = loginAsDriver();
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
            given().cookie("TMS_SESSION", session)
                    .header("X-App-Version", "1.0.0")
                    .contentType(ContentType.JSON)
                    .body(payload)
                    .post("/api/v1/driver/client-logs")
                    .then()
                    .statusCode(202);
        }

        given().cookie("TMS_SESSION", session)
                .header("X-App-Version", "1.0.0")
                .contentType(ContentType.JSON)
                .body(payload)
                .post("/api/v1/driver/client-logs")
                .then()
                .statusCode(429)
                .body("code", equalTo("RATE_LIMITED"));
    }
}
