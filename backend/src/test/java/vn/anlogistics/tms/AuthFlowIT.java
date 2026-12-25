package vn.anlogistics.tms;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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

    private UUID company() {
        return jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
    }

    private TestAccounts.CreatedAccount flaggedAccount(String role) {
        var account =
                TestAccounts.createWithPassword(jdbc, reloader, company(), passwordEncoder.encode(PASSWORD), role);
        jdbc.sql("update identity.users set must_change_password = true where id = :id")
                .param("id", account.userId())
                .update();
        return account;
    }

    private Response login(String phone, String password, String oldCookie) {
        var request = given().port(port).contentType(ContentType.JSON);
        if (oldCookie != null) {
            request.cookie("SESSION", oldCookie);
        }
        return request.body("{\"phone\":\"" + phone + "\",\"password\":\"" + password + "\",\"client\":\"WEB\"}")
                .post("/api/v1/auth/login");
    }

    private Response changePassword(String session, String current, String next) {
        var xsrf =
                given().port(port).cookie("SESSION", session).get("/api/v1/me").cookie("XSRF-TOKEN");
        return given().port(port)
                .cookie("SESSION", session)
                .cookie("XSRF-TOKEN", xsrf)
                .header("X-XSRF-TOKEN", xsrf)
                .contentType(ContentType.JSON)
                .body("{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}")
                .post("/api/v1/me/password");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "DISPATCHER", "ACCOUNTANT", "DIRECTOR", "DRIVER"})
    void tc501i1_temporaryPasswordOpensNothingButThePasswordChange(String role) {
        var account = flaggedAccount(role);
        var session = login(account.phone(), PASSWORD, null).cookie("SESSION");

        for (var path : List.of("/orders", "/trips", "/statements", "/driver/bootstrap", "/driver/trips", "/stream")) {
            given().port(port)
                    .cookie("SESSION", session)
                    .get("/api/v1" + path)
                    .then()
                    .statusCode(403)
                    .body("code", equalTo("PASSWORD_CHANGE_REQUIRED"));
        }
        given().port(port)
                .cookie("SESSION", session)
                .get("/api/v1/me")
                .then()
                .statusCode(200)
                .body("mustChangePassword", equalTo(true));

        changePassword(session, PASSWORD, PASSWORD)
                .then()
                .statusCode(422)
                .body("errors[0].code", equalTo("PASSWORD_UNCHANGED"));
        changePassword(session, PASSWORD, "AnLog!2026#Own").then().statusCode(204);

        // Cùng phiên đi tiếp, chỉ còn quyền của vai trò quyết định
        given().port(port)
                .cookie("SESSION", session)
                .get("DRIVER".equals(role) ? "/api/v1/driver/bootstrap" : "/api/v1/orders")
                .then()
                .statusCode(200);
    }

    @Test
    void tc501i1_recordedWorkOfADriverStillArrives() {
        var session = login(flaggedAccount("DRIVER").phone(), PASSWORD, null).cookie("SESSION");
        var xsrf =
                given().port(port).cookie("SESSION", session).get("/api/v1/me").cookie("XSRF-TOKEN");
        for (var path : List.of("events:batch", "events/undeliverable", "uploads")) {
            var code = given().port(port)
                    .cookie("SESSION", session)
                    .cookie("XSRF-TOKEN", xsrf)
                    .header("X-XSRF-TOKEN", xsrf)
                    .contentType(ContentType.JSON)
                    .body("{}")
                    .post("/api/v1/driver/" + path)
                    .then()
                    .extract()
                    .statusCode();
            // Nội dung rỗng bị use case từ chối, không phải bị chặn vì mật khẩu
            assertThat(code).as(path).isIn(400, 422);
        }
    }

    @Test
    void tc501i2_changeEndsOtherSessionsAndThatDeviceCanLogInAgain() {
        var account = flaggedAccount("DISPATCHER");
        var first = login(account.phone(), PASSWORD, null).cookie("SESSION");
        var second = login(account.phone(), PASSWORD, null).cookie("SESSION");

        changePassword(first, PASSWORD, "AnLog!2026#Own").then().statusCode(204);

        given().port(port).cookie("SESSION", first).get("/api/v1/me").then().statusCode(200);
        given().port(port)
                .cookie("SESSION", second)
                .get("/api/v1/me")
                .then()
                .statusCode(401)
                .body("code", equalTo("SESSION_REVOKED"));
        // Máy kia còn giữ cookie của phiên vừa bị thu hồi
        login(account.phone(), "AnLog!2026#Own", second).then().statusCode(200);
    }

    @Test
    void tc501i2_failedLoginBeforeTheChangeDoesNotEndThePresentSession() {
        var phone = flaggedAccount("DISPATCHER").phone();
        var first = login(phone, PASSWORD, null).cookie("SESSION");
        var other = login(phone, PASSWORD, null).cookie("SESSION");
        // Gõ sai mật khẩu ở /login khi đang có phiên: máy chủ đổi mã phiên trước khi kiểm mật khẩu (EP-008-R09)
        var refused = login(phone, "sai-mat-khau", first);
        refused.then().statusCode(401);
        var present = refused.cookie("SESSION");
        assertThat(present).isNotBlank().isNotEqualTo(first);

        changePassword(present, PASSWORD, "AnLog!2026#Own").then().statusCode(204);

        given().port(port).cookie("SESSION", present).get("/api/v1/me").then().statusCode(200);
        given().port(port).cookie("SESSION", other).get("/api/v1/me").then().statusCode(401);
    }

    @Test
    void tc501i2_cookieOfAFlaggedSessionBlocksNeitherLoginNorPublicPages() {
        var flagged =
                login(flaggedAccount("DISPATCHER").phone(), PASSWORD, null).cookie("SESSION");
        var other = TestAccounts.createWithPassword(
                jdbc, reloader, company(), passwordEncoder.encode(PASSWORD), "DISPATCHER");

        for (var path : List.of("/p/khong-co", "/t/khong-co")) {
            assertThat(given().port(port).cookie("SESSION", flagged).get(path).statusCode())
                    .as(path)
                    .isEqualTo(given().port(port).get(path).statusCode())
                    .isNotEqualTo(403);
        }
        login(other.phone(), PASSWORD, flagged).then().statusCode(200);
    }
}
