package vn.anlogistics.tms.shared.web;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.matchesPattern;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import vn.anlogistics.tms.IntegrationTestBase;

/** Mỗi phản hồi có header X-Request-Id (tab 4 § Quy ước API, dòng Truy vết). */
class RequestIdIT extends IntegrationTestBase {

    @LocalServerPort
    int port;

    @Test
    void echoesClientRequestId() {
        given().port(port)
                .header("X-Request-Id", "abc-123")
                .get("/actuator/health")
                .then()
                .header("X-Request-Id", equalTo("abc-123"));
    }

    @Test
    void generatesRequestIdWhenMissing() {
        given().port(port).get("/actuator/health").then().header("X-Request-Id", matchesPattern("[0-9a-f-]{36}"));
    }

    @Test
    void replacesInvalidRequestId() {
        given().port(port)
                .header("X-Request-Id", "bad id with spaces")
                .get("/actuator/health")
                .then()
                .header("X-Request-Id", matchesPattern("[0-9a-f-]{36}"));
    }
}
