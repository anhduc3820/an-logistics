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
import org.junit.jupiter.api.Test;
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

    /** Thân yêu cầu hợp lệ cho endpoint ghi, khoá {@code "POST /api/v1/…"}; {@code {{uniq}}} sinh hậu tố duy nhất. */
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
                    "{\"groupCode\":\"CANCEL\",\"code\":\"PERM_{{uniq}}\",\"label\":\"Kiểm thử quyền\",\"requiresPhoto\":false,\"requiresNote\":false,\"sortOrder\":50}"),
            Map.entry(
                    "PUT /api/v1/reason-codes/{id}",
                    "{\"label\":\"Sửa lý do\",\"requiresPhoto\":false,\"requiresNote\":false,\"sortOrder\":50,\"archived\":false,\"version\":0}"),
            Map.entry("POST /api/v1/driver/consents", "{\"action\":\"GRANT\",\"policyVersion\":\"1.0\"}"),
            // P05: masterdata
            Map.entry(
                    "POST /api/v1/vehicle-types",
                    "{\"code\":\"VT_{{uniq}}\",\"name\":\"Xe tải 5T\",\"kind\":\"TRUCK\",\"payloadKg\":5000,\"grossWeightKg\":9500,\"bodyType\":\"CLOSED\"}"),
            Map.entry(
                    "PUT /api/v1/vehicle-types/{id}",
                    "{\"code\":\"VT_{{uniq}}\",\"name\":\"Xe tải 5T\",\"kind\":\"TRUCK\",\"payloadKg\":5000,\"grossWeightKg\":9500,\"bodyType\":\"CLOSED\",\"archived\":false,\"version\":0}"),
            Map.entry("POST /api/v1/customers", "{\"code\":\"KH_{{uniq}}\",\"name\":\"Khách kiểm thử\"}"),
            Map.entry(
                    "PUT /api/v1/customers/{id}",
                    "{\"code\":\"KH_{{uniq}}\",\"name\":\"Khách kiểm thử\",\"pickupMinPhotos\":0,\"deliveryMinPhotos\":1,\"signatureRequired\":false,\"documentPhotoRequired\":false,\"recipientNameRequired\":true,\"paperworkRequired\":false,\"paperworkReturnRequired\":false,\"noShare\":false,\"archived\":false,\"version\":0}"),
            Map.entry(
                    "PUT /api/v1/customers/{id}/notification-settings",
                    "{\"emailEnabled\":false,\"emails\":[],\"events\":[\"DELIVERED\"],\"version\":0}"),
            Map.entry(
                    "POST /api/v1/customers/{id}/parties",
                    "{\"code\":\"PT_{{uniq}}\",\"name\":\"Kho kiểm thử\",\"kind\":\"WAREHOUSE\"}"),
            Map.entry(
                    "PUT /api/v1/customers/{id}/parties/{partyId}",
                    "{\"code\":\"PT_{{uniq}}\",\"name\":\"Kho kiểm thử\",\"kind\":\"WAREHOUSE\",\"archived\":false,\"version\":0}"),
            Map.entry(
                    "POST /api/v1/contracts",
                    "{\"customerId\":\"00000000-0000-0000-0000-000000000001\",\"code\":\"HD_{{uniq}}\",\"validFrom\":\"2026-01-01\",\"periodType\":\"MONTH\",\"periodAnchorDay\":1,\"assignmentRule\":\"LAST_DELIVERY_DONE\"}"),
            Map.entry(
                    "PUT /api/v1/contracts/{id}",
                    "{\"code\":\"HD_{{uniq}}\",\"validFrom\":\"2026-01-01\",\"periodType\":\"MONTH\",\"periodAnchorDay\":1,\"assignmentRule\":\"LAST_DELIVERY_DONE\",\"archived\":false,\"version\":0}"),
            Map.entry(
                    "POST /api/v1/locations",
                    "{\"name\":\"Kho Thủ Đức\",\"addressText\":\"TP. Thủ Đức, TP.HCM\",\"lat\":10.849,\"lng\":106.771,\"geofenceRadiusM\":200}"),
            Map.entry(
                    "PUT /api/v1/locations/{id}",
                    "{\"name\":\"Kho Thủ Đức\",\"addressText\":\"TP. Thủ Đức, TP.HCM\",\"lat\":10.849,\"lng\":106.771,\"geofenceRadiusM\":200,\"archived\":false,\"version\":0}"),
            Map.entry("POST /api/v1/carriers", "{\"code\":\"NX_{{uniq}}\",\"name\":\"Nhà xe kiểm thử\"}"),
            Map.entry(
                    "PUT /api/v1/carriers/{id}",
                    "{\"code\":\"NX_{{uniq}}\",\"name\":\"Nhà xe kiểm thử\",\"archived\":false,\"version\":0}"),
            Map.entry("POST /api/v1/carriers/{id}/vehicles", "{\"plate\":\"51C-888.99\"}"),
            Map.entry("POST /api/v1/carriers/{id}/drivers", "{\"fullName\":\"Tài xế thuê ngoài\"}"),
            // P05: fleet
            Map.entry(
                    "POST /api/v1/compliance-document-types",
                    "{\"code\":\"DOC_{{uniq}}\",\"ownerType\":\"VEHICLE\",\"name\":\"Giấy tờ kiểm thử\",\"hasExpiry\":true,\"blocksAssignment\":false}"),
            Map.entry(
                    "PUT /api/v1/compliance-document-types/{id}",
                    "{\"name\":\"Giấy tờ kiểm thử\",\"hasExpiry\":true,\"blocksAssignment\":false,\"archived\":false,\"version\":0}"),
            Map.entry(
                    "POST /api/v1/vehicles",
                    "{\"plate\":\"51C-{{uniq}}\",\"vehicleTypeId\":\"00000000-0000-0000-0000-000000000001\",\"ownership\":\"OWNED\"}"),
            Map.entry(
                    "PUT /api/v1/vehicles/{id}",
                    "{\"plate\":\"51C-{{uniq}}\",\"vehicleTypeId\":\"00000000-0000-0000-0000-000000000001\",\"ownership\":\"OWNED\",\"archived\":false,\"version\":0}"),
            Map.entry(
                    "POST /api/v1/vehicles/{id}/availability",
                    "{\"availability\":\"MAINTENANCE\",\"note\":\"Bảo dưỡng định kỳ\",\"version\":0}"),
            Map.entry(
                    "POST /api/v1/vehicles/{id}/documents",
                    "{\"docType\":\"INSPECTION\",\"expiresOn\":\"2027-06-30\"}"),
            Map.entry(
                    "PUT /api/v1/vehicles/{id}/documents/{docId}",
                    "{\"expiresOn\":\"2027-06-30\",\"archived\":false,\"version\":0}"),
            Map.entry(
                    "POST /api/v1/drivers",
                    "{\"userId\":\"00000000-0000-0000-0000-000000000001\",\"employeeCode\":\"TX-{{uniq}}\"}"),
            Map.entry(
                    "PUT /api/v1/drivers/{id}",
                    "{\"employeeCode\":\"TX-{{uniq}}\",\"status\":\"ACTIVE\",\"archived\":false,\"version\":0}"),
            Map.entry(
                    "POST /api/v1/drivers/{id}/documents",
                    "{\"docType\":\"DRIVER_LICENSE\",\"expiresOn\":\"2030-01-01\",\"licenseClasses\":[\"C1\"],\"licenseScheme\":\"LAW_2024\"}"),
            Map.entry(
                    "PUT /api/v1/drivers/{id}/documents/{docId}",
                    "{\"expiresOn\":\"2030-01-01\",\"licenseClasses\":[\"C1\"],\"licenseScheme\":\"LAW_2024\",\"archived\":false,\"version\":0}"),
            Map.entry(
                    "POST /api/v1/drivers/{id}/leaves",
                    "{\"fromDate\":\"2026-07-01\",\"toDate\":\"2026-07-03\",\"note\":\"Nghỉ phép\"}"),
            Map.entry(
                    "PUT /api/v1/drivers/{id}/leaves/{leaveId}",
                    "{\"fromDate\":\"2026-07-01\",\"toDate\":\"2026-07-04\",\"note\":\"Nghỉ phép\",\"version\":0}"),
            // P07: execution (tài xế)
            Map.entry(
                    "POST /api/v1/driver/events:batch",
                    "{\"deviceId\":\"0193a6d1-7c2e-7b10-9f3e-2b8c1d4e5f60\",\"events\":[]}"),
            Map.entry(
                    "POST /api/v1/driver/events/undeliverable",
                    "{\"deviceId\":\"0193a6d1-7c2e-7b10-9f3e-2b8c1d4e5f60\",\"events\":[]}"),
            Map.entry(
                    "POST /api/v1/driver/client-logs",
                    "{\"deviceId\":\"0193a6d1-7c2e-7b10-9f3e-2b8c1d4e5f60\",\"entries\":[{\"level\":\"WARN\",\"code\":\"STORAGE_PERSIST_DENIED\",\"message\":\"Trình duyệt từ chối lưu bền\"}]}"),
            // P08: order
            Map.entry(
                    "POST /api/v1/orders",
                    "{\"type\":\"DELIVERY\",\"customerId\":\"00000000-0000-0000-0000-000000000001\",\"sourceChannel\":\"PHONE\",\"points\":[{\"seq\":1,\"type\":\"PICKUP\",\"addressText\":\"Kho\"},{\"seq\":2,\"type\":\"DELIVERY\",\"addressText\":\"Đại lý\"}]}"),
            Map.entry(
                    "PUT /api/v1/orders/{id}",
                    "{\"sourceChannel\":\"PHONE\",\"points\":[{\"seq\":1,\"type\":\"PICKUP\",\"addressText\":\"Kho\"},{\"seq\":2,\"type\":\"DELIVERY\",\"addressText\":\"Đại lý\"}],\"reasonCode\":\"DATA_ENTRY_ERROR\",\"version\":0}"),
            Map.entry("POST /api/v1/orders/{id}/cancel", "{\"reasonCode\":\"CUSTOMER_CANCELLED\",\"version\":0}"),
            Map.entry(
                    "POST /api/v1/orders/{id}/reschedule",
                    "{\"pointId\":\"00000000-0000-0000-0000-000000000001\",\"reasonCode\":\"RECEIVER_CLOSED\",\"version\":0}"),
            Map.entry("POST /api/v1/orders/{id}/split", "{\"children\":[{\"weightKg\":1}]}"),
            Map.entry("POST /api/v1/orders/{id}/uploads", "{\"contentType\":\"image/jpeg\",\"contentLength\":1000}"),
            Map.entry("POST /api/v1/orders/{id}/return", "{\"reasonCode\":\"OTHER\",\"photoKeys\":[]}"),
            // P21: đơn định kỳ
            Map.entry(
                    "POST /api/v1/recurring-orders",
                    "{\"name\":\"Tuyến A\",\"customerId\":\"00000000-0000-0000-0000-000000000001\",\"template\":{\"type\":\"DELIVERY\",\"sourceChannel\":\"PHONE\",\"points\":[{\"seq\":1,\"type\":\"PICKUP\",\"addressText\":\"Kho\"},{\"seq\":2,\"type\":\"DELIVERY\",\"addressText\":\"Đại lý\"}],\"items\":[]},\"weekdays\":[1,3],\"validFrom\":\"2026-12-16\",\"skipDates\":[]}"),
            Map.entry(
                    "PUT /api/v1/recurring-orders/{id}",
                    "{\"name\":\"Tuyến A\",\"customerId\":\"00000000-0000-0000-0000-000000000001\",\"template\":{\"type\":\"DELIVERY\",\"sourceChannel\":\"PHONE\",\"points\":[{\"seq\":1,\"type\":\"PICKUP\",\"addressText\":\"Kho\"},{\"seq\":2,\"type\":\"DELIVERY\",\"addressText\":\"Đại lý\"}],\"items\":[]},\"weekdays\":[1,3],\"validFrom\":\"2026-12-16\",\"skipDates\":[],\"version\":0}"),
            Map.entry("POST /api/v1/recurring-orders/{id}/pause", "{\"version\":0}"),
            Map.entry("POST /api/v1/recurring-orders/{id}/resume", "{\"version\":0}"),
            Map.entry("POST /api/v1/recurring-orders/{id}/archive", "{\"version\":0}"),
            Map.entry("POST /api/v1/trips", "{\"orderIds\":[\"00000000-0000-7000-8000-000000000000\"]}"),
            Map.entry(
                    "POST /api/v1/trips/{id}/assign",
                    "{\"vehicleId\":\"00000000-0000-7000-8000-000000000000\","
                            + "\"driverId\":\"00000000-0000-7000-8000-000000000000\",\"version\":0}"),
            Map.entry("POST /api/v1/trips/{id}/dispatch", "{\"version\":0}"),
            Map.entry("POST /api/v1/trips/{id}/recall", "{\"version\":0}"),
            Map.entry(
                    "PUT /api/v1/trips/{id}",
                    "{\"orderIds\":[\"00000000-0000-7000-8000-000000000000\"],\"version\":0}"),
            Map.entry("POST /api/v1/trips/{id}/cancel", "{\"version\":0}"),
            Map.entry("PUT /api/v1/tracking/device-mappings", "{\"mappings\":[]}"),
            Map.entry("POST /api/v1/paperwork/{orderId}/receive", "{\"version\":0}"),
            Map.entry("POST /api/v1/paperwork/{orderId}/return-to-customer", "{\"version\":0}"),
            Map.entry(
                    "POST /api/v1/trips/{id}/backfill-events",
                    "{\"reasonCode\":\"OUTSOURCED\",\"documentPhotoKeys\":[],\"events\":[{\"eventId\":\"00000000-0000-7000-8000-000000000000\",\"type\":\"STOP_ARRIVED\",\"deviceTime\":\"2026-01-01T00:00:00Z\"}]}"),
            Map.entry(
                    "POST /api/v1/trips/{id}/backfill-uploads",
                    "{\"key\":\"proofs/00000000-0000-7000-8000-000000000000/2026/12/0193a6d2-19f0-7c41-8a55-3e9d2f0b7a11.jpg\","
                            + "\"contentType\":\"image/jpeg\",\"contentLength\":1024,"
                            + "\"sha256\":\"e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855\"}"),
            Map.entry(
                    "POST /api/v1/trips/{id}/transfer",
                    "{\"reasonCode\":\"BREAKDOWN\",\"reasonNote\":\"Hỏng\",\"version\":0}"),
            Map.entry(
                    "POST /api/v1/undelivered-events/{id}/resolve",
                    "{\"resolution\":\"DISMISSED\",\"note\":\"x\",\"version\":0}"),
            Map.entry("POST /api/v1/work-items/{id}/assign", "{\"version\":0}"),
            Map.entry("POST /api/v1/work-items/{id}/close", "{\"resolutionNote\":\"x\",\"version\":0}"),
            Map.entry("POST /api/v1/work-items/{id}/resolve-return", "{\"mode\":\"MANUAL\",\"version\":0}"),
            Map.entry("POST /api/v1/notifications/{id}/read", "{}"),
            Map.entry("POST /api/v1/tracking-links/{id}/revoke", "{\"version\":0}"),
            Map.entry(
                    "POST /api/v1/driver/push-subscriptions",
                    "{\"deviceId\":\"00000000-0000-7000-8000-000000000000\","
                            + "\"endpoint\":\"https://push.example.com/x\",\"p256dh\":\"k\",\"auth\":\"a\"}"),
            Map.entry(
                    "POST /api/v1/driver/uploads",
                    "{\"key\":\"proofs/00000000-0000-7000-8000-000000000000/2026/12/0193a6d2-19f0-7c41-8a55-3e9d2f0b7a11.jpg\","
                            + "\"contentType\":\"image/jpeg\",\"contentLength\":1024,"
                            + "\"sha256\":\"e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855\"}"),
            Map.entry(
                    "POST /api/v1/trips/{id}/corrections",
                    "{\"field\":\"ODOMETER_END\",\"newValue\":\"120.0\",\"reasonCode\":\"ODOMETER_MISREAD\"}"),
            Map.entry("POST /api/v1/corrections/{id}/approve", "{\"version\":0}"),
            Map.entry("POST /api/v1/corrections/{id}/reject", "{\"version\":0,\"decisionNote\":\"Không khớp\"}"),
            Map.entry("POST /api/v1/settlement/periods/{id}/close", "{\"version\":0}"),
            Map.entry(
                    "POST /api/v1/settlement/periods/{id}/customer-confirmation",
                    "{\"version\":0,\"confirmedOn\":\"2026-12-05\"}"),
            Map.entry(
                    "POST /api/v1/settlement/periods/{id}/reopen-requests",
                    "{\"version\":0,\"reasonCode\":\"DATA_ERROR\"}"),
            Map.entry("POST /api/v1/settlement/reopen-requests/{id}/approve", "{\"version\":0}"),
            Map.entry(
                    "POST /api/v1/settlement/discrepancies/{id}/ignore",
                    "{\"version\":0,\"note\":\"Khách đã đồng ý\"}"),
            Map.entry(
                    "POST /api/v1/settlement/reopen-requests/{id}/reject",
                    "{\"version\":0,\"decisionNote\":\"Chưa đủ căn cứ\"}"));

    /** Tham số truy vấn bắt buộc: thiếu thì Spring trả 400 trước cả khi kiểm quyền. */
    private static final Map<String, String> QUERY_STRINGS = Map.of(
            "GET /api/v1/tracking-links", "?orderId={uuid}",
            "POST /api/v1/tracking-links", "?orderId={uuid}",
            "GET /api/v1/outbound-messages", "?orderId={uuid}");

    /** Endpoint có tham chiếu ID trong thân hoặc tham số bắt buộc: người đủ quyền có thể nhận 422 (người thiếu quyền vẫn 403). */
    private static final Set<String> ALLOW_422_WHEN_PERMITTED = Set.of(
            "POST /api/v1/me/password",
            "POST /api/v1/orders",
            "POST /api/v1/recurring-orders",
            "PUT /api/v1/recurring-orders/{id}",
            "POST /api/v1/trips",
            "POST /api/v1/contracts",
            "POST /api/v1/vehicles",
            "POST /api/v1/drivers",
            "POST /api/v1/driver/uploads",
            "GET /api/v1/tracking-links",
            "GET /api/v1/outbound-messages",
            "POST /api/v1/tracking-links",
            "GET /api/v1/geocode");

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

    /**
     * BUG-008: người thiếu quyền gửi thân sai hoặc thiếu tham số vẫn nhận 403, không nhận lỗi kiểm dữ liệu (Đ-76). Gom
     * vào một test vì chỉ khác nhau ở endpoint và vai trò.
     */
    @Test
    void BUG008_deniedRolesGet403BeforeTheirInputIsRead() throws IOException {
        var company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        var passwordHash = passwordEncoder.encode(TEST_PASSWORD);
        var matrix = matrix();
        var endpoints = endpoints();
        var wrong = new ArrayList<String>();
        int checked = 0;
        for (var role : ROLES) {
            var credentials = login(TestAccounts.createWithPassword(jdbc, reloader, company, passwordHash, role));
            for (var endpoint : endpoints) {
                var expected = EndpointExpectation.of(endpoint.permission(), role, matrix, false);
                if (!expected.contains(403) || expected.contains(200)) {
                    continue;
                }
                var request = given().port(port)
                        .cookie("SESSION", credentials.sessionCookie())
                        .cookie("XSRF-TOKEN", credentials.xsrfToken())
                        .header("X-XSRF-TOKEN", credentials.xsrfToken());
                if (endpoint.hasBody()) {
                    request.contentType(ContentType.JSON).body("{}");
                }
                var path = PATH_PARAMETER.matcher(endpoint.path()).replaceAll("khong-phai-uuid");
                var status = request.request(endpoint.method(), path).statusCode();
                checked++;
                if (status != 403) {
                    wrong.add(role + " " + endpoint.method() + " " + endpoint.path() + " -> " + status);
                }
            }
        }
        assertThat(checked).isGreaterThan(100);
        assertThat(wrong).isEmpty();
    }

    /** SSE không bao giờ kết thúc: chỉ đọc mã trạng thái rồi đóng, không đợi hết thân. */
    private int streamStatus(String path, SessionCredentials credentials) {
        try (var client = java.net.http.HttpClient.newHttpClient()) {
            var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:" + port + path))
                    .header("Accept", "text/event-stream");
            if (credentials != null) {
                request.header("Cookie", "SESSION=" + credentials.sessionCookie());
            }
            var response = client.send(request.build(), java.net.http.HttpResponse.BodyHandlers.ofInputStream());
            response.body().close();
            return response.statusCode();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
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
        var endpointKey = endpoint.method() + " " + endpoint.path();
        if (expected.contains(200) && ALLOW_422_WHEN_PERMITTED.contains(endpointKey)) {
            expected.add(404);
            expected.add(422);
        }
        var path = PATH_PARAMETER
                .matcher(endpoint.path())
                .replaceAll(match -> UUID.randomUUID().toString());
        path += QUERY_STRINGS
                .getOrDefault(endpointKey, "")
                .replace("{uuid}", UUID.randomUUID().toString());
        var request = given().port(port);
        if (role != null) {
            var creds = sessions.get(role);
            request.cookie("SESSION", creds.sessionCookie());
            if (!"GET".equals(endpoint.method())) {
                request.cookie("XSRF-TOKEN", creds.xsrfToken()).header("X-XSRF-TOKEN", creds.xsrfToken());
            }
        }
        if (endpoint.hasBody()) {
            var body = BODIES.get(endpointKey);
            assertThat(body)
                    .as("thêm thân yêu cầu hợp lệ vào BODIES cho %s %s", endpoint.method(), endpoint.path())
                    .isNotNull();
            var uniqueSuffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
            request.contentType(ContentType.JSON).body(body.replace("{{uniq}}", uniqueSuffix));
        }
        var status = "/api/v1/stream".equals(endpoint.path())
                ? streamStatus(path, role == null ? null : sessions.get(role))
                : request.request(endpoint.method(), path).statusCode();
        if ("POST".equals(endpoint.method()) && "/api/v1/auth/logout".equals(endpoint.path()) && role != null) {
            sessions.put(role, login(accounts.get(role)));
        }
        assertThat(status).isIn(expected);
    }
}
