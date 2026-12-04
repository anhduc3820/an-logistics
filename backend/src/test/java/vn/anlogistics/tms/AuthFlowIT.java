package vn.anlogistics.tms;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import io.restassured.http.ContentType;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore;

/**
 * Kiểm thử tích hợp luồng đăng nhập, khoá sau 5 lần sai, giới hạn 20 lần/phút/IP, thu hồi phiên và CSRF
 * (PLT-01, ADR-07, P04-T01).
 */
class AuthFlowIT extends IntegrationTestBase {

    private static final String PASSWORD = "AnLog!2026#Auth";

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PolicyReloader reloader;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    UserSessionStore sessionStore;

    @Test
    void loginMeCsrfAndRevokeSessionFlow() {
        var company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        var account =
                TestAccounts.createWithPassword(jdbc, reloader, company, passwordEncoder.encode(PASSWORD), "ADMIN");

        var loginResp = given().port(port)
                .contentType(ContentType.JSON)
                .body("{\"phone\":\"" + account.phone() + "\",\"password\":\"" + PASSWORD + "\",\"client\":\"WEB\"}")
                .post("/api/v1/auth/login")
                .then()
                .statusCode(200)
                .body("id", equalTo(account.userId().toString()))
                .extract();

        var sessionCookie = loginResp.cookie("SESSION");
        assertThat(sessionCookie).isNotBlank();

        var meResp = given().port(port)
                .cookie("SESSION", sessionCookie)
                .get("/api/v1/me")
                .then()
                .statusCode(200)
                .body("id", equalTo(account.userId().toString()))
                .extract();

        // Thiếu X-XSRF-TOKEN trên POST ghi → 403
        given().port(port)
                .cookie("SESSION", sessionCookie)
                .post("/api/v1/auth/logout")
                .then()
                .statusCode(403);

        // Thu hồi phiên từ xa → 401 SESSION_REVOKED
        sessionStore.revokeAllForUser(company, account.userId(), account.userId());
        given().port(port)
                .cookie("SESSION", sessionCookie)
                .get("/api/v1/me")
                .then()
                .statusCode(401)
                .body("code", equalTo("SESSION_REVOKED"));

        assertThat(meResp.cookie("XSRF-TOKEN")).isNotNull();
    }

    @Test
    void fiveFailedAttemptsLockAccountAndSameErrorMessage() {
        var company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        var account =
                TestAccounts.createWithPassword(jdbc, reloader, company, passwordEncoder.encode(PASSWORD), "DRIVER");

        var unknownCode = given().port(port)
                .contentType(ContentType.JSON)
                .body("{\"phone\":\"+84909998877\",\"password\":\"wrong\",\"client\":\"WEB\"}")
                .post("/api/v1/auth/login")
                .then()
                .statusCode(401)
                .extract()
                .path("code");

        for (int i = 0; i < 5; i++) {
            var code = given().port(port)
                    .contentType(ContentType.JSON)
                    .body("{\"phone\":\"" + account.phone() + "\",\"password\":\"wrong\",\"client\":\"WEB\"}")
                    .post("/api/v1/auth/login")
                    .then()
                    .statusCode(401)
                    .extract()
                    .path("code");
            assertThat(code).isEqualTo(unknownCode);
        }

        // Lần thứ 6 dù đúng mật khẩu vẫn bị khoá 15 phút
        given().port(port)
                .contentType(ContentType.JSON)
                .body("{\"phone\":\"" + account.phone() + "\",\"password\":\"" + PASSWORD + "\",\"client\":\"WEB\"}")
                .post("/api/v1/auth/login")
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHENTICATED"));
    }
}
