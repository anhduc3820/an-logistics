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
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;

/**
 * Mọi endpoint × mọi vai trò (và người chưa đăng nhập): 2xx / 401 / 403 / 404 đúng theo {@code x-permission} và ma
 * trận quyền (tab 7, tab 9 § Chiến lược kiểm thử). Danh sách lấy từ tài liệu OpenAPI mà {@code OpenApiExportIT} ghi ra
 * {@code api/openapi.yaml}, nên endpoint mới tự vào bảng; endpoint thiếu {@code x-permission} làm kiểm thử lỗi. Đăng
 * nhập giả bằng header tới khi có đăng nhập thật ở P04.
 */
@Import(TestWebSecurityConfig.class)
class EndpointPermissionIT extends IntegrationTestBase {

    private static final List<String> ROLES = List.of("ADMIN", "DISPATCHER", "ACCOUNTANT", "DIRECTOR", "DRIVER");
    private static final Set<String> METHODS = Set.of("get", "post", "put", "patch", "delete");
    private static final Pattern PATH_PARAMETER = Pattern.compile("\\{[^/}]+}");

    /** Thân yêu cầu hợp lệ cho endpoint ghi, khoá {@code "POST /api/v1/…"}; thiếu thì kiểm thử lỗi. */
    private static final Map<String, String> BODIES = Map.of();

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PolicyReloader reloader;

    @Autowired
    JsonMapper json;

    record Endpoint(String method, String path, Object permission, boolean hasBody) {}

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
        var users = new LinkedHashMap<String, UUID>();
        ROLES.forEach(role -> users.put(role, TestAccounts.create(jdbc, reloader, company, role)));
        var matrix = matrix();
        var endpoints = endpoints();
        // bảng không bao giờ rỗng mà vẫn xanh
        assertThat(endpoints).extracting(e -> e.method() + " " + e.path()).contains("GET /api/v1/audit-log");

        var tests = new ArrayList<DynamicTest>();
        var callers = new ArrayList<String>(ROLES);
        callers.add(null);
        for (var endpoint : endpoints) {
            for (var role : callers) {
                var name = endpoint.method() + " " + endpoint.path() + " " + (role == null ? "ANONYMOUS" : role);
                tests.add(dynamicTest(name, () -> call(endpoint, role, users.get(role), company, matrix)));
            }
        }
        return tests;
    }

    private void call(Endpoint endpoint, String role, UUID user, UUID company, Map<String, List<String>> matrix) {
        var hasPathParameter = PATH_PARAMETER.matcher(endpoint.path()).find();
        var expected = EndpointExpectation.of(endpoint.permission(), role, matrix, hasPathParameter);
        var path = PATH_PARAMETER
                .matcher(endpoint.path())
                .replaceAll(match -> UUID.randomUUID().toString());
        var request = given().port(port);
        if (user != null) {
            request.header(TestWebSecurityConfig.TEST_USER_HEADER, user.toString())
                    .header(TestWebSecurityConfig.TEST_COMPANY_HEADER, company.toString())
                    .header(TestWebSecurityConfig.TEST_ROLES_HEADER, role);
        }
        if (endpoint.hasBody()) {
            var body = BODIES.get(endpoint.method() + " " + endpoint.path());
            assertThat(body)
                    .as("thêm thân yêu cầu hợp lệ vào BODIES cho %s %s", endpoint.method(), endpoint.path())
                    .isNotNull();
            request.contentType(ContentType.JSON).body(body);
        }
        var status = request.request(endpoint.method(), path).statusCode();
        assertThat(status).isIn(expected);
    }
}
