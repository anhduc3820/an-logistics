package vn.anlogistics.tms.notification;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;

/** TRK-04, Đ-47: {@code /t/{code}} công khai, không lộ dữ liệu khác, 404 đồng nhất, giới hạn 30 lần/phút/IP. */
class TrackingPageIT extends IntegrationTestBase {

    private static final String ACTIVE = "T".repeat(22);
    private static final String EXPIRED = "U".repeat(22);
    private static final String REVOKED = "V".repeat(22);
    private static final String UNKNOWN = "W".repeat(22);

    private static final String POINTS = """
            [{"orderPointId":"%s","type":"DELIVERY","seq":1,"locationName":"Kho Thủ Đức","windowFrom":null,
              "windowTo":null,"arrivedAt":null,"completedAt":null,"result":"DONE",
              "photos":[{"proofId":"%s","s3Key":"proofs/secret/a.jpg"}]}]""";

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    private UUID company;

    @BeforeEach
    void data() {
        jdbc.sql("delete from shared.rate_limit_buckets").update();
        jdbc.sql("delete from notification.tracking_links").update();
        jdbc.sql("delete from notification.tracked_orders").update();
        company = jdbc.sql("select id from shared.companies limit 1")
                .query(UUID.class)
                .single();
        UUID order = trackedOrder("DH-IT-1");
        UUID expiredOrder = trackedOrder("DH-IT-2");
        UUID revokedOrder = trackedOrder("DH-IT-3");
        link(order, ACTIVE, null, null);
        link(expiredOrder, EXPIRED, Instant.now().minus(Duration.ofSeconds(1)), null);
        link(revokedOrder, REVOKED, null, Instant.now());
    }

    @Test
    void activePageIsPublicAndShowsOnlyItsOwnOrder() {
        var response = given().port(port).get("/t/" + ACTIVE);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.header("Content-Type")).startsWith("text/html");
        assertThat(response.header("Cache-Control")).contains("no-store");
        assertThat(response.header("X-Robots-Tag")).contains("noindex");
        String body = response.asString();
        assertThat(body).contains("DH-IT-1").contains("Kho Thủ Đức");
        assertThat(body).doesNotContain("DH-IT-2").doesNotContain("DH-IT-3").doesNotContain("secret");
    }

    @Test
    void photoRedirectsToSignedUrlAndOutOfRangeIs404() {
        var ok = given().port(port).redirects().follow(false).get("/t/" + ACTIVE + "/photos/1");
        assertThat(ok.statusCode()).isEqualTo(302);
        assertThat(ok.header("Location")).isNotBlank();
        assertThat(given().port(port)
                        .redirects()
                        .follow(false)
                        .get("/t/" + ACTIVE + "/photos/2")
                        .statusCode())
                .isEqualTo(404);
    }

    @Test
    void expiredRevokedUnknownAndMalformedCodesLookTheSame() {
        for (String code : new String[] {EXPIRED, REVOKED, UNKNOWN, "x"}) {
            var response = given().port(port).get("/t/" + code);
            assertThat(response.statusCode()).as(code).isEqualTo(404);
            assertThat(response.jsonPath().getString("code")).isEqualTo("NOT_FOUND");
        }
    }

    @Test
    void thirtyFirstCallWithinAMinuteIsRateLimited() {
        for (int i = 0; i < 30; i++) {
            assertThat(given().port(port).get("/t/" + UNKNOWN).statusCode()).isEqualTo(404);
        }
        assertThat(given().port(port).get("/t/" + ACTIVE).statusCode()).isEqualTo(429);
    }

    private UUID trackedOrder(String code) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                        insert into notification.tracked_orders (
                            order_id, company_id, customer_id, order_code, order_type, status, points)
                        values (:id, :company, :customer, :code, 'STANDARD', 'DONE', cast(:points as jsonb))""")
                .param("id", id)
                .param("company", company)
                .param("customer", UUID.randomUUID())
                .param("code", code)
                .param("points", POINTS.formatted(UUID.randomUUID(), UUID.randomUUID()))
                .update();
        return id;
    }

    private void link(UUID order, String code, Instant expiresAt, Instant revokedAt) {
        jdbc.sql("""
                        insert into notification.tracking_links (company_id, order_id, code, expires_at, revoked_at)
                        values (:company, :order, :code, :expiresAt, :revokedAt)""")
                .param("company", company)
                .param("order", order)
                .param("code", code)
                .param("expiresAt", expiresAt == null ? null : Timestamp.from(expiresAt))
                .param("revokedAt", revokedAt == null ? null : Timestamp.from(revokedAt))
                .update();
    }
}
