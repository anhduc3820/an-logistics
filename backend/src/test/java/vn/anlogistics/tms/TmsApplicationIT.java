package vn.anlogistics.tms;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;

class TmsApplicationIT extends IntegrationTestBase {

    @LocalServerPort
    int port;

    @Test
    void contextLoadsOnPostgisAndRedis_healthIsUp() {
        given().port(port).when().get("/actuator/health").then().statusCode(200).body("status", equalTo("UP"));
    }

    @Test
    void otherPathsAreClosedUntilIdentityExists() {
        given().port(port).when().get("/api/v1/anything").then().statusCode(403);
    }
}
