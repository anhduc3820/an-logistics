package vn.anlogistics.tms.shared.web;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.TestWebSecurityConfig;

/** Problem Details RFC 9457 và mã lỗi ở tab 4 § Mã lỗi; lỗi 500 chỉ trả requestId (tab 7). */
@Import(TestWebSecurityConfig.class)
class ErrorHandlingIT extends IntegrationTestBase {

    @LocalServerPort
    int port;

    @Test
    void businessRuleViolationIs422WithCodeErrorsAndRequestId() {
        given().port(port)
                .get("/api/v1/test-errors/business")
                .then()
                .statusCode(422)
                .contentType("application/problem+json")
                .body("code", equalTo("VEHICLE_NOT_ELIGIBLE"))
                .body("type", equalTo("https://tms.anlogistics.vn/errors/vehicle-not-eligible"))
                .body("errors[0].field", equalTo("vehicleId"))
                .body("errors[0].code", equalTo("OVER_CAPACITY"))
                .body("requestId", notNullValue());
    }

    @Test
    void malformedJsonIs400() {
        given().port(port)
                .contentType(ContentType.JSON)
                .body("{\"name\": ")
                .post("/api/v1/test-errors/validate")
                .then()
                .statusCode(400)
                .body("code", equalTo("MALFORMED_REQUEST"));
    }

    @Test
    void BUG007_missingPrimitiveFieldIsNamed() {
        given().port(port)
                .contentType(ContentType.JSON)
                .body("{\"name\": \"a\", \"inner\": {\"count\": 1}}")
                .post("/api/v1/test-errors/primitives")
                .then()
                .statusCode(400)
                .body("code", equalTo("MALFORMED_REQUEST"))
                .body("errors[0].field", equalTo("archived"));
    }

    @Test
    void BUG007_wrongTypeInNestedObjectIsNamedWithoutEchoingTheValue() {
        given().port(port)
                .contentType(ContentType.JSON)
                .body("{\"name\": \"a\", \"archived\": false, \"inner\": {\"count\": \"0901234567x\"}}")
                .post("/api/v1/test-errors/primitives")
                .then()
                .statusCode(400)
                .body("errors[0].field", equalTo("inner.count"))
                .body("errors[0].message", not(containsString("0901234567")));
    }

    @Test
    void unknownFieldIs400() {
        given().port(port)
                .contentType(ContentType.JSON)
                .body("{\"name\": \"a\", \"extra\": 1}")
                .post("/api/v1/test-errors/validate")
                .then()
                .statusCode(400)
                .body("code", equalTo("MALFORMED_REQUEST"));
    }

    @Test
    void beanValidationIs422WithFieldErrors() {
        given().port(port)
                .contentType(ContentType.JSON)
                .body("{\"name\": \"\"}")
                .post("/api/v1/test-errors/validate")
                .then()
                .statusCode(422)
                .body("code", equalTo("VALIDATION_FAILED"))
                .body("errors[0].field", equalTo("name"));
    }

    @Test
    void optimisticLockIs409VersionConflict() {
        given().port(port)
                .get("/api/v1/test-errors/conflict")
                .then()
                .statusCode(409)
                .body("code", equalTo("VERSION_CONFLICT"));
    }

    @Test
    void accessDeniedInsideUseCaseIs403Forbidden() {
        given().port(port)
                .get("/api/v1/test-errors/denied")
                .then()
                .statusCode(403)
                .body("code", equalTo("FORBIDDEN"));
    }

    @Test
    void unexpectedErrorIs500WithoutDetails() {
        given().port(port)
                .get("/api/v1/test-errors/boom")
                .then()
                .statusCode(500)
                .body("code", equalTo("INTERNAL_ERROR"))
                .body("requestId", notNullValue())
                .body("$", not(hasKey("detail")))
                .body("$", not(hasKey("trace")));
    }
}
