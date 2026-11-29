package vn.anlogistics.tms.shared.web;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.TestWebSecurityConfig;

/**
 * POST tạo mới nhận Idempotency-Key (UUID): cùng khoá, cùng người trong 24 giờ trả lại kết quả cũ (tab 4 § Quy ước
 * API); cùng khoá mà khác thân yêu cầu → 409 DUPLICATE (Đ-05); không có header thì xử lý bình thường (Đ-31).
 */
@Import(TestWebSecurityConfig.class)
class IdempotencyIT extends IntegrationTestBase {

    @LocalServerPort
    int port;

    private Response post(String user, String key, String name) {
        var request = given().port(port)
                .header(TestWebSecurityConfig.TEST_USER_HEADER, user)
                .contentType(ContentType.JSON)
                .body("{\"name\":\"" + name + "\"}");
        if (key != null) {
            request = request.header("Idempotency-Key", key);
        }
        return request.post("/api/v1/test-idem");
    }

    @Test
    void sameKeySameUserSameBodyReplaysFirstResponse() {
        var user = UUID.randomUUID().toString();
        var key = UUID.randomUUID().toString();
        int before = TestIdempotencyController.CALLS.get();

        var first = post(user, key, "a");
        var second = post(user, key, "a");

        assertThat(first.statusCode()).isEqualTo(201);
        assertThat(second.statusCode()).isEqualTo(201);
        assertThat(second.jsonPath().getString("id")).isEqualTo(first.jsonPath().getString("id"));
        assertThat(TestIdempotencyController.CALLS.get() - before).isEqualTo(1);
    }

    @Test
    void sameKeyDifferentBodyIs409Duplicate() {
        var user = UUID.randomUUID().toString();
        var key = UUID.randomUUID().toString();
        post(user, key, "a");

        post(user, key, "b").then().statusCode(409).body("code", equalTo("DUPLICATE"));
    }

    @Test
    void sameKeyDifferentUserIsProcessedSeparately() {
        var key = UUID.randomUUID().toString();
        var first = post(UUID.randomUUID().toString(), key, "a");
        var second = post(UUID.randomUUID().toString(), key, "a");

        assertThat(second.jsonPath().getString("id"))
                .isNotEqualTo(first.jsonPath().getString("id"));
    }

    @Test
    void missingHeaderIsProcessedNormally() {
        var user = UUID.randomUUID().toString();
        var first = post(user, null, "a");
        var second = post(user, null, "a");

        assertThat(second.jsonPath().getString("id"))
                .isNotEqualTo(first.jsonPath().getString("id"));
    }

    @Test
    void serverErrorReleasesKeySoClientCanRetry() {
        var user = UUID.randomUUID().toString();
        var key = UUID.randomUUID().toString();
        TestIdempotencyController.FAILING_CALLS.set(0);

        var first = given().port(port)
                .header(TestWebSecurityConfig.TEST_USER_HEADER, user)
                .header("Idempotency-Key", key)
                .contentType(ContentType.JSON)
                .body("{\"name\":\"a\"}")
                .post("/api/v1/test-idem/flaky");
        var retry = given().port(port)
                .header(TestWebSecurityConfig.TEST_USER_HEADER, user)
                .header("Idempotency-Key", key)
                .contentType(ContentType.JSON)
                .body("{\"name\":\"a\"}")
                .post("/api/v1/test-idem/flaky");

        assertThat(first.statusCode()).isEqualTo(500);
        assertThat(retry.statusCode()).isEqualTo(201);
    }

    @Test
    void shortFormUuidIs400() {
        post(UUID.randomUUID().toString(), "1-1-1-1-1", "a")
                .then()
                .statusCode(400)
                .body("code", equalTo("MALFORMED_REQUEST"));
    }

    @Test
    void keyThatIsNotUuidIs400() {
        post(UUID.randomUUID().toString(), "not-a-uuid", "a")
                .then()
                .statusCode(400)
                .body("code", equalTo("MALFORMED_REQUEST"));
    }
}
