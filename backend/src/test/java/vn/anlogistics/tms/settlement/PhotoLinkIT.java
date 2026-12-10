package vn.anlogistics.tms.settlement;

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

/** RPT-01, Đ-25: {@code /p/{code}} công khai, mã sai và hết hạn trả cùng một 404, giới hạn 30 lần/phút/IP. */
class PhotoLinkIT extends IntegrationTestBase {

    private static final String ACTIVE = "A".repeat(22);
    private static final String EXPIRED = "B".repeat(22);
    private static final String UNKNOWN = "C".repeat(22);

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @BeforeEach
    void links() {
        jdbc.sql("delete from shared.rate_limit_buckets").update();
        jdbc.sql("delete from settlement.photo_links").update();
        insert(ACTIVE, Instant.now().plus(Duration.ofDays(1)));
        insert(EXPIRED, Instant.now().minus(Duration.ofSeconds(1)));
    }

    @Test
    void activeCodeRedirectsWithoutLogin() {
        var response = get(ACTIVE);
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.header("Location")).isNotBlank();
        assertThat(response.header("Cache-Control")).isEqualTo("no-store");
    }

    @Test
    void expiredUnknownAndMalformedCodesLookTheSame() {
        for (String code : new String[] {EXPIRED, UNKNOWN, "x"}) {
            var response = get(code);
            assertThat(response.statusCode()).isEqualTo(404);
            assertThat(response.jsonPath().getString("code")).isEqualTo("NOT_FOUND");
        }
    }

    @Test
    void thirtyFirstCallWithinAMinuteIsRateLimited() {
        for (int i = 0; i < 30; i++) {
            assertThat(get(UNKNOWN).statusCode()).isEqualTo(404);
        }
        assertThat(get(ACTIVE).statusCode()).isEqualTo(429);
    }

    private io.restassured.response.Response get(String code) {
        return given().port(port).redirects().follow(false).get("/p/" + code);
    }

    private void insert(String code, Instant expiresAt) {
        jdbc.sql("""
                        insert into settlement.photo_links (code, company_id, proof_id, s3_key, expires_at)
                        select :code, id, :proof, 'proofs/test.jpg', :expiresAt from shared.companies limit 1""")
                .param("code", code)
                .param("proof", UUID.randomUUID())
                .param("expiresAt", Timestamp.from(expiresAt))
                .update();
    }
}
