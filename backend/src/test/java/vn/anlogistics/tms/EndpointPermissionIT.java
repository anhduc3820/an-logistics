package vn.anlogistics.tms;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import io.restassured.http.ContentType;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;

/**
 * Mọi endpoint × mọi vai trò (và người chưa đăng nhập): 2xx / 401 / 403 / 404 đúng theo {@code x-permission} và ma
 * trận quyền (tab 7, tab 9 § Chiến lược kiểm thử). Dùng đăng nhập thật qua {@code POST /api/v1/auth/login} kèm cookie
 * {@code SESSION} và {@code X-XSRF-TOKEN} (P04-T01).
 */
class EndpointPermissionIT extends IntegrationTestBase {

    private static final List<String> ROLES = List.of("ADMIN", "DISPATCHER", "ACCOUNTANT", "DIRECTOR", "DRIVER");
    private static final Set<String> METHODS = Set.of("get", "post", "put", "patch", "delete");
    private static final Pattern PATH_PARAMETER = Pattern.compile("\\{[^/}]+}");
    private static final String TEST_PASSWORD = "AnLog!2026#Test";

    /** Thân yêu cầu hợp lệ cho endpoint ghi, khoá {@code "POST /api/v1/…"}; thiếu thì kiểm thử lỗi. */
    private static final Map<String, String> BODIES = Map.ofEntries(
            Map.entry(
                    "POST /api/v1/auth/login",
                    "{\"phone\":\"+84901112233\",\"password\":\"wrong-password\",\"client\":\"WEB\"}"),
            Map.entry(
                    "POST /api/v1/me/password",
                    "{\"currentPassword\":\"wrong-pass\",\"newPassword\":\"AnLog!2026#New\"}"),
            Map.entry(
                    "POST /api/v1/users",
                    "{\"phone\":\"+84908887766\",\"fullName\":\"Người dùng mới\",\"password\":\"AnLog!2026#Safe\",\"roleCodes\":[\"DRIVER\"]}"),
            Map.entry(
                    "PUT /api/v1/users/{id}",
                    "{\"phone\":\"+84908887755\",\"fullName\":\"Đã sửa\",\"status\":\"ACTIVE\",\"version\":0}"),
            Map.entry("POST /api/v1/users/{id}/reset-password", "{\"newPassword\":\"AnLog!2026#Reset\"}"),
            Map.entry("PUT /api/v1/roles/{id}/permissions", "{\"permissions\":[\"order.read\"],\"version\":0}"),
            Map.entry("POST /api/v1/roles/{id}/archive", "{\"version\":0}"),
            Map.entry("PUT /api/v1/settings", "{\"values\":{\"geofence.default_radius_m\":200}}"),
            Map.entry(
                    "POST /api/v1/reason-codes",
                    "{\"groupCode\":\"CANCEL\",\"code\":\"PERM_TEST_CODE\",\"label\":\"Kiểm thử quyền\",\"requiresPhoto\":false,\"requiresNote\":false,\"sortOrder\":50}"),
            Map.entry(
                    "PUT /api/v1/reason-codes/{id}",
                    "{\"label\":\"Sửa lý do\",\"requiresPhoto\":false,\"requiresNote\":false,\"sortOrder\":50,\"archived\":false,\"version\":0}"),
            Map.entry("POST /api/v1/driver/consents", "{\"action\":\"GRANT\",\"policyVersion\":\"1.0\"}"));

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PolicyReloader reloader;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JsonMapper json;

    record Endpoint(String method, String path, Object permission, boolean hasBody) {}

    record SessionCredentials(String sessionCookie, String xsrfToken) {}

    @SuppressWarnings("unchecked")
    private List<Endpoint> endpoints() {
        var document = given().port(port)
                .get("/v3/api-docs")
                .then()
                .statusCode(200)
                .extract()
                .asString();
        Map<String, Object> root = json.readValue(document, Map.class);
        var paths = (Map<String, Map<String, Object>>) root.getOrDefault("paths", Map.of());
        var found = new ArrayList<Endpoint>();
        paths.forEach((path, operations) -> operations.forEach((method, value) -> {
            if (METHODS.contains(method)) {
                var operation = (Map<String, Object>) value;
                found.add(new Endpoint(
                        method.toUpperCase(Locale.ROOT),
                        path,
                        operation.get("x-permission"),
                        operation.containsKey("requestBody")));
            }
        }));
        return found;
    }

    private static Map<String, List<String>> matrix() throws IOException {
        try (InputStream in = new ClassPathResource("authz/permission-matrix.yaml").getInputStream()) {
            return new Yaml().load(in);
        }
    }

    @TestFactory
    List<DynamicTest> everyEndpointForEveryRole() throws IOException {
        var company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        var passwordHash = passwordEncoder.encode(TEST_PASSWORD);
        var accounts = new LinkedHashMap<String, TestAccounts.CreatedAccount>();
        var sessions = new LinkedHashMap<String, SessionCredentials>();
        ROLES.forEach(role -> {
            var account = TestAccounts.createWithPassword(jdbc, reloader, company, passwordHash, role);
            accounts.put(role, account);
            sessions.put(role, login(account));
        });
        var matrix = matrix();
        var endpoints = endpoints();
        assertThat(endpoints).extracting(e -> e.method() + " " + e.path()).contains("GET /api/v1/audit-log");

        var tests = new ArrayList<DynamicTest>();
        var callers = new ArrayList<String>(ROLES);
        callers.add(null);
        for (var endpoint : endpoints) {
            if ("POST".equals(endpoint.method()) && "/api/v1/auth/login".equals(endpoint.path())) {
                // /auth/login được kiểm riêng trong AuthFlowIT để không chạm giới hạn 20 lần/phút/IP
                continue;
            }
            for (var role : callers) {
                var name = endpoint.method() + " " + endpoint.path() + " " + (role == null ? "ANONYMOUS" : role);
                tests.add(dynamicTest(name, () -> call(endpoint, role, accounts, sessions, matrix)));
            }
        }
        return tests;
    }

    private SessionCredentials login(TestAccounts.CreatedAccount account) {
        var response = given().port(port)
                .contentType(ContentType.JSON)
                .body("{\"phone\":\"" + account.phone() + "\",\"password\":\"" + TEST_PASSWORD
                        + "\",\"client\":\"WEB\"}")
                .post("/api/v1/auth/login")
                .then()
                .statusCode(200)
                .extract();
        var sessionCookie = response.cookie("SESSION");
        var xsrf = response.cookie("XSRF-TOKEN");
        if (xsrf == null) {
            xsrf = given().port(port)
                    .cookie("SESSION", sessionCookie)
                    .get("/api/v1/me")
                    .then()
                    .statusCode(200)
                    .extract()
                    .cookie("XSRF-TOKEN");
        }
        return new SessionCredentials(sessionCookie, xsrf == null ? "" : xsrf);
    }

    private void call(
            Endpoint endpoint,
            String role,
            Map<String, TestAccounts.CreatedAccount> accounts,
            Map<String, SessionCredentials> sessions,
            Map<String, List<String>> matrix) {
        var hasPathParameter = PATH_PARAMETER.matcher(endpoint.path()).find();
        var expected = new ArrayList<>(EndpointExpectation.of(endpoint.permission(), role, matrix, hasPathParameter));
        if ("POST".equals(endpoint.method()) && "/api/v1/me/password".equals(endpoint.path()) && role != null) {
            expected.add(422);
        }
        var path = PATH_PARAMETER
                .matcher(endpoint.path())
                .replaceAll(match -> UUID.randomUUID().toString());
        var request = given().port(port);
        if (role != null) {
            var creds = sessions.get(role);
            request.cookie("SESSION", creds.sessionCookie());
            if (!"GET".equals(endpoint.method())) {
                request.cookie("XSRF-TOKEN", creds.xsrfToken()).header("X-XSRF-TOKEN", creds.xsrfToken());
            }
        }
        if (endpoint.hasBody()) {
            var body = BODIES.get(endpoint.method() + " " + endpoint.path());
            assertThat(body)
                    .as("thêm thân yêu cầu hợp lệ vào BODIES cho %s %s", endpoint.method(), endpoint.path())
                    .isNotNull();
            request.contentType(ContentType.JSON).body(body);
        }
        var status = request.request(endpoint.method(), path).statusCode();
        if ("POST".equals(endpoint.method()) && "/api/v1/auth/logout".equals(endpoint.path()) && role != null) {
            sessions.put(role, login(accounts.get(role)));
        }
        assertThat(status).isIn(expected);
    }
}
