package vn.anlogistics.tms;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class TmsApplicationIT {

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
