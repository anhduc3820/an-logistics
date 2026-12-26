package vn.anlogistics.tms.order;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;

import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;

/**
 * ORD-01…ORD-05 trên PostGIS thật, ứng dụng chạy bằng {@code tms_app}: SQL của kho đơn, quyền DB (không xoá dòng,
 * Đ-35), tìm kiếm và việc xuất file.
 */
class OrderApiIT extends IntegrationTestBase {

    private static final String TEST_PASSWORD = "AnLog!2026#Test";

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    PolicyReloader reloader;

    @Autowired
    vn.anlogistics.tms.shared.FileStorage storage;

    @Autowired
    OrderStore store;

    @Autowired
    OrderContentStore contentStore;

    private record Session(String cookie, String xsrf) {}

    private static Session cachedSession;

    private Session session() {
        if (cachedSession != null) {
            return cachedSession;
        }
        var account = TestAccounts.createWithPassword(
                jdbc, reloader, company(), passwordEncoder.encode(TEST_PASSWORD), "DISPATCHER");
        var response = given().port(port)
                .contentType(ContentType.JSON)
                .body(Map.of("phone", account.phone(), "password", TEST_PASSWORD, "client", "WEB"))
                .post("/api/v1/auth/login")
                .then()
                .statusCode(200)
                .extract();
        String cookie = response.cookie("SESSION");
        String xsrf = response.cookie("XSRF-TOKEN");
        if (xsrf == null) {
            xsrf = given().port(port)
                    .cookie("SESSION", cookie)
                    .get("/api/v1/me")
                    .then()
                    .statusCode(200)
                    .extract()
                    .cookie("XSRF-TOKEN");
        }
        cachedSession = new Session(cookie, xsrf == null ? "" : xsrf);
        return cachedSession;
    }

    private RequestSpecification api() {
        var s = session();
        return given().port(port)
                .cookie("SESSION", s.cookie())
                .cookie("XSRF-TOKEN", s.xsrf())
                .header("X-XSRF-TOKEN", s.xsrf())
                .contentType(ContentType.JSON);
    }

    private UUID company() {
        return jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
    }

    private UUID customer() {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into masterdata.customers (id, company_id, code, name) values (:id, :company, :code, 'KH')")
                .param("id", id)
                .param("company", company())
                .param("code", "KH-" + id.toString().substring(0, 8))
                .update();
        return id;
    }

    private static Map<String, Object> point(int seq, String type, String address) {
        return Map.of("seq", seq, "type", type, "addressText", address, "lat", 10.77, "lng", 106.7);
    }

    private static Map<String, Object> item(int seq, String name) {
        return Map.of("seq", seq, "name", name, "unit", "bao", "quantity", 10);
    }

    private static Map<String, Object> orderBody(UUID customerId, String ref) {
        return Map.of(
                "type",
                "DELIVERY",
                "customerId",
                customerId.toString(),
                "customerRef",
                ref,
                "sourceChannel",
                "PHONE",
                "totalWeightKg",
                1000,
                "totalPackages",
                100,
                "points",
                List.of(
                        point(1, "PICKUP", "Kho Long Hậu"),
                        point(2, "DELIVERY", "Đại lý A"),
                        point(3, "DELIVERY", "Đại lý B")),
                "items",
                List.of(item(1, "Gạo"), item(2, "Đường")));
    }

    /** Thân PUT không có {@code type}, {@code customerId}: máy chủ từ chối trường lạ (tab 7). */
    private static Map<String, Object> updateBody(UUID customerId, String ref) {
        var body = new java.util.HashMap<>(orderBody(customerId, ref));
        body.remove("type");
        body.remove("customerId");
        return body;
    }

    private String create(String ref) {
        return api().body(orderBody(customer(), ref))
                .post("/api/v1/orders")
                .then()
                .statusCode(201)
                .body("order.code", startsWith("DH-"))
                .body("points", hasSize(3))
                .extract()
                .path("order.id");
    }

    @Test
    void updateKeepsRemovedRowsAndRestoresThem() {
        var customerId = customer();
        String id = api().body(orderBody(customerId, "PO-EDIT"))
                .post("/api/v1/orders")
                .then()
                .statusCode(201)
                .extract()
                .path("order.id");
        var shorter = updateBody(customerId, "PO-EDIT");
        shorter.put("points", List.of(point(1, "PICKUP", "Kho mới"), point(2, "DELIVERY", "Đại lý A")));
        shorter.put("items", List.of(item(1, "Gạo")));
        shorter.put("reasonCode", "DATA_ENTRY_ERROR");
        shorter.put("version", 0);

        api().body(shorter)
                .put("/api/v1/orders/" + id)
                .then()
                .statusCode(200)
                .body("points", hasSize(2))
                .body("points[0].addressText", equalTo("Kho mới"))
                .body("items", hasSize(1));
        assertThat(count("ordering.order_points", id)).isEqualTo(3);
        assertThat(count("ordering.order_items", id)).isEqualTo(2);

        var restored = updateBody(customerId, "PO-EDIT");
        restored.put("reasonCode", "DATA_ENTRY_ERROR");
        restored.put("version", 1);
        api().body(restored).put("/api/v1/orders/" + id).then().statusCode(200).body("points", hasSize(3));
        assertThat(count("ordering.order_points", id)).isEqualTo(3);
    }

    private int count(String table, String orderId) {
        return jdbc.sql("select count(*) from " + table + " where order_id = :id")
                .param("id", UUID.fromString(orderId))
                .query(Integer.class)
                .single();
    }

    @Test
    void searchSplitRescheduleCancelAndReturn() {
        String id = create("PO-FLOW-77");

        api().queryParam("q", "flow-77")
                .get("/api/v1/orders")
                .then()
                .statusCode(200)
                .body("items[0].id", equalTo(id));

        List<String> children = api().body(Map.of(
                        "children",
                        List.of(Map.of("weightKg", 600, "packages", 60), Map.of("weightKg", 400, "packages", 40))))
                .post("/api/v1/orders/" + id + "/split")
                .then()
                .statusCode(201)
                .extract()
                .path("id");
        assertThat(children).hasSize(2);

        String deliveryPoint = api().get("/api/v1/orders/" + children.get(0))
                .then()
                .statusCode(200)
                .extract()
                .path("points[1].id");
        api().body(Map.of("pointId", deliveryPoint, "reasonCode", "RECEIVER_CLOSED", "version", 0))
                .post("/api/v1/orders/" + children.get(0) + "/reschedule")
                .then()
                .statusCode(200)
                .body("order.status", equalTo("RESCHEDULED"))
                .body("points", hasSize(4));

        api().body(Map.of("reasonCode", "CUSTOMER_CANCELLED", "version", 0))
                .post("/api/v1/orders/" + children.get(1) + "/cancel")
                .then()
                .statusCode(200)
                .body("order.status", equalTo("CANCELLED"));

        String failedReason =
                jdbc.sql("""
                        select code from settings.reason_codes
                        where company_id = :company and group_code = 'FAILED' order by sort_order limit 1""").param("company", company()).query(String.class).single();
        String photoKey = api().body(Map.of("contentType", "image/jpeg", "contentLength", 1000))
                .post("/api/v1/orders/" + children.get(0) + "/uploads")
                .then()
                .statusCode(200)
                .extract()
                .path("key");
        api().get("/api/v1/orders/" + children.get(0))
                .then()
                .statusCode(200)
                .body("children", org.hamcrest.Matchers.empty());
        // Điểm đã hẹn lại không trả được nữa; cho điểm giao còn lại thất bại như tài xế báo
        jdbc.sql("update ordering.order_points set status = 'FAILED' where order_id = :id and seq = 3")
                .param("id", UUID.fromString(children.get(0)))
                .update();
        // Kho cục bộ không nhận PUT từ URL ký sẵn nên ghi tệp trực tiếp như trình duyệt đã tải lên
        storage.putObject(vn.anlogistics.tms.shared.FileStorage.Bucket.PROOFS, photoKey, new byte[] {1}, "image/jpeg");
        api().body(Map.of("reasonCode", failedReason, "photoKeys", List.of(photoKey)))
                .post("/api/v1/orders/" + children.get(0) + "/return")
                .then()
                .statusCode(201)
                .body("order.type", equalTo("RETURN"))
                .body("order.returnOfOrderId", equalTo(children.get(0)));
    }

    @Test
    void BR05_rejectsRescheduleOfPointAlreadyOnATrip() {
        String id = create("PO-ONTRIP");
        String deliveryPoint = api().get("/api/v1/orders/" + id)
                .then()
                .statusCode(200)
                .extract()
                .path("points[1].id");

        for (String status : List.of("PLANNED", "IN_PROGRESS")) {
            jdbc.sql("update ordering.order_points set status = :status where id = :id")
                    .param("status", status)
                    .param("id", UUID.fromString(deliveryPoint))
                    .update();

            api().body(Map.of("pointId", deliveryPoint, "reasonCode", "RECEIVER_CLOSED", "version", 0))
                    .post("/api/v1/orders/" + id + "/reschedule")
                    .then()
                    .statusCode(409)
                    .body("code", equalTo("INVALID_STATE_TRANSITION"));
        }
        assertThat(count("ordering.order_points", id)).isEqualTo(3);
    }

    @Test
    void ignoresStopTaskChangedOlderThanLastApplied() {
        String id = create("PO-STALE");
        UUID point = UUID.fromString(api().get("/api/v1/orders/" + id)
                .then()
                .statusCode(200)
                .extract()
                .path("points[1].id"));
        Instant newer = Instant.parse("2026-12-07T03:00:00Z");

        contentStore.updatePointFromStopTask(
                company(), point, OrderPointStatus.DONE, UUID.randomUUID(), null, newer, newer);
        contentStore.updatePointFromStopTask(
                company(), point, OrderPointStatus.PLANNED, UUID.randomUUID(), null, newer.minusSeconds(60), newer);

        assertThat(jdbc.sql("select status from ordering.order_points where id = :id")
                        .param("id", point)
                        .query(String.class)
                        .single())
                .isEqualTo("DONE");
    }

    @Test
    void sameIdempotencyKeyCreatesOneOrder() {
        var body = orderBody(customer(), "PO-IDEM");
        var key = UUID.randomUUID().toString();

        String first = api().header("Idempotency-Key", key)
                .body(body)
                .post("/api/v1/orders")
                .then()
                .statusCode(201)
                .extract()
                .path("order.id");
        api().header("Idempotency-Key", key)
                .body(body)
                .post("/api/v1/orders")
                .then()
                .statusCode(201)
                .body("order.id", equalTo(first));

        api().queryParam("q", "PO-IDEM")
                .queryParam("sort", "code,asc")
                .get("/api/v1/orders")
                .then()
                .statusCode(200)
                .body("total", equalTo(1));
    }

    @Test
    void exportCreatesDownloadableJob() {
        create("PO-EXPORT");

        String jobId = api().get("/api/v1/orders/export")
                .then()
                .statusCode(200)
                .body("status", equalTo("DONE"))
                .extract()
                .path("jobId");

        api().get("/api/v1/exports/" + jobId)
                .then()
                .statusCode(200)
                .body("status", equalTo("DONE"))
                .body("kind", equalTo("ORDERS_XLSX"));
    }

    @Test
    void ORD01_createsOrderFromWeChat() {
        var body = new java.util.HashMap<>(orderBody(customer(), "PO-WECHAT"));
        body.put("sourceChannel", "WECHAT");

        String id = api().body(body)
                .post("/api/v1/orders")
                .then()
                .statusCode(201)
                .extract()
                .path("order.id");

        api().get("/api/v1/orders/" + id).then().statusCode(200).body("order.sourceChannel", equalTo("WECHAT"));
    }

    /** Đ-77: đơn đang có của khách vừa lưu trữ vẫn sửa được, nhưng không tạo đơn mới. */
    @Test
    void BR01_archivedCustomerKeepsOldOrdersButGetsNoNewOne() {
        var customerId = customer();
        String id = api().body(orderBody(customerId, "PO-ARCHIVED"))
                .post("/api/v1/orders")
                .then()
                .statusCode(201)
                .extract()
                .path("order.id");
        jdbc.sql("update masterdata.customers set archived_at = now() where id = :id")
                .param("id", customerId)
                .update();

        api().body(orderBody(customerId, "PO-NEW"))
                .post("/api/v1/orders")
                .then()
                .statusCode(422)
                .body("errors[0].code", equalTo("CUSTOMER_ARCHIVED"));
        var edited = updateBody(customerId, "PO-ARCHIVED-2");
        edited.put("reasonCode", "DATA_ENTRY_ERROR");
        edited.put("version", 0);
        api().body(edited).put("/api/v1/orders/" + id).then().statusCode(200);
    }

    /** Đ-77: % và _ là ký tự thường trong ô tìm kiếm. */
    @Test
    void searchTreatsWildcardsAsOrdinaryCharacters() {
        String id = create("QA_100%");
        create("QAX100Y");

        api().queryParam("q", "qa_100%")
                .get("/api/v1/orders")
                .then()
                .statusCode(200)
                .body("items.id", equalTo(List.of(id)));
        for (String path : List.of("customers", "locations", "vehicles")) {
            String name = path.equals("vehicles") ? "q" : "search";
            api().queryParam(name, "%_%")
                    .get("/api/v1/" + path)
                    .then()
                    .statusCode(200)
                    .body("items", hasSize(0));
        }
    }

    /** Đ-77: PostgreSQL từ chối giá trị thì là lỗi dữ liệu 422, không phải 500. */
    @Test
    void valueTheDatabaseCannotStoreIs422() {
        api().body(orderBody(customer(), "PO\u0000NUL"))
                .post("/api/v1/orders")
                .then()
                .statusCode(422)
                .body("code", equalTo("VALIDATION_FAILED"));
    }
}
