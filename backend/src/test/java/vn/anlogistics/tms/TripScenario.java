package vn.anlogistics.tms;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.startsWith;

import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;

/** Dữ liệu và phiên đăng nhập dùng chung cho kiểm thử tích hợp về chuyến (P09). */
public abstract class TripScenario extends IntegrationTestBase {

    private static final String TEST_PASSWORD = "AnLog!2026#Test";

    private static final AtomicInteger TRIP_SLOTS = new AtomicInteger();

    @LocalServerPort
    protected int port;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    PolicyReloader reloader;

    protected record Session(UUID userId, String cookie, String xsrf) {}

    protected record Driver(Session session, UUID driverId) {}

    protected Session login(String role) {
        var account =
                TestAccounts.createWithPassword(jdbc, reloader, company(), passwordEncoder.encode(TEST_PASSWORD), role);
        var response = given().port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "phone",
                        account.phone(),
                        "password",
                        TEST_PASSWORD,
                        "client",
                        role.equals("DRIVER") ? "DRIVER_PWA" : "WEB"))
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
        return new Session(account.userId(), cookie, xsrf == null ? "" : xsrf);
    }

    protected RequestSpecification as(Session session) {
        return given().port(port)
                .cookie("SESSION", session.cookie())
                .cookie("XSRF-TOKEN", session.xsrf())
                .header("X-XSRF-TOKEN", session.xsrf())
                .header("X-App-Version", "9.0.0")
                .contentType(ContentType.JSON);
    }

    protected UUID company() {
        return jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
    }

    protected Driver driver() {
        var session = login("DRIVER");
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                        insert into fleet.drivers (id, company_id, user_id, employee_code)
                        values (:id, :company, :user, :code)""")
                .param("id", id)
                .param("company", company())
                .param("user", session.userId())
                .param("code", "TX-" + id.toString().substring(0, 8))
                .update();
        document("DRIVER", id, "DRIVER_LICENSE", "C", LocalDate.of(2099, 1, 1));
        return new Driver(session, id);
    }

    protected void putOnLeave(Driver driver) {
        jdbc.sql("""
                        insert into fleet.driver_leaves (company_id, driver_id, from_date, to_date)
                        values (:company, :driver, :from, :to)""")
                .param("company", company())
                .param("driver", driver.driverId())
                .param("from", LocalDate.of(2000, 1, 1))
                .param("to", LocalDate.of(2099, 1, 1))
                .update();
    }

    protected UUID vehicle() {
        UUID type = UUID.randomUUID();
        jdbc.sql("""
                        insert into masterdata.vehicle_types (id, company_id, code, name, kind, payload_kg,
                            gross_weight_kg)
                        values (:id, :company, :code, 'Xe tải 8 tấn', 'TRUCK', 8000, 15000)""")
                .param("id", type)
                .param("company", company())
                .param("code", "LX-" + type.toString().substring(0, 8))
                .update();
        UUID id = UUID.randomUUID();
        String plate = "51C-" + id.toString().substring(0, 8);
        jdbc.sql("""
                        insert into fleet.vehicles (id, company_id, plate, plate_normalized, kind, vehicle_type_id)
                        values (:id, :company, :plate, :plate, 'TRUCK', :type)""")
                .param("id", id)
                .param("company", company())
                .param("plate", plate)
                .param("type", type)
                .update();
        for (String docType : List.of("INSPECTION", "BADGE", "MANDATORY_INSURANCE")) {
            document("VEHICLE", id, docType, null, LocalDate.of(2099, 1, 1));
        }
        return id;
    }

    protected void document(
            String ownerType, UUID ownerId, String docType, @Nullable String licenseClass, LocalDate expiresOn) {
        jdbc.sql("""
                        insert into fleet.compliance_documents (company_id, owner_type, owner_id, doc_type, expires_on,
                            license_classes, license_scheme)
                        values (:company, :ownerType, :ownerId, :docType, :expiresOn,
                            string_to_array(:classes, ','), :scheme)""")
                .param("company", company())
                .param("ownerType", ownerType)
                .param("ownerId", ownerId)
                .param("docType", docType)
                .param("expiresOn", expiresOn)
                .param("classes", licenseClass == null ? "" : licenseClass)
                .param("scheme", licenseClass == null ? null : "LAW_2024")
                .update();
    }

    protected UUID customer() {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                        insert into masterdata.customers (id, company_id, code, name, delivery_min_photos,
                            signature_required)
                        values (:id, :company, :code, 'Công ty Gạo Thử', 2, true)""")
                .param("id", id)
                .param("company", company())
                .param("code", "KH-" + id.toString().substring(0, 8))
                .update();
        return id;
    }

    /** Đơn một điểm lấy, một điểm giao, địa chỉ nhập tay có người liên hệ. */
    protected String order(Session dispatcher, UUID customerId) {
        return order(dispatcher, customerId, orderPoints());
    }

    protected String order(Session dispatcher, UUID customerId, List<Map<String, Object>> points) {
        return as(dispatcher)
                .body(Map.of(
                        "type",
                        "DELIVERY",
                        "customerId",
                        customerId.toString(),
                        "sourceChannel",
                        "PHONE",
                        "cargoDescription",
                        "Gạo bao",
                        "totalWeightKg",
                        1000,
                        "points",
                        points))
                .post("/api/v1/orders")
                .then()
                .statusCode(201)
                .extract()
                .path("order.id");
    }

    /** Hai điểm của đơn do {@link #order} tạo; sửa đơn đã vào chuyến phải gửi lại đúng như vậy (Đ-35). */
    protected static List<Map<String, Object>> orderPoints() {
        return List.of(point(1, "PICKUP", "Kho Long Hậu"), point(2, "DELIVERY", "Đại lý A"));
    }

    protected static Map<String, Object> point(int seq, String type, String address) {
        return Map.of(
                "seq",
                seq,
                "type",
                type,
                "addressText",
                address,
                "lat",
                10.77,
                "lng",
                106.7,
                "contactName",
                "Anh Tư",
                "contactPhone",
                "0901000001");
    }

    /** Mỗi chuyến một khoảng giờ riêng để không vô tình vướng cảnh báo trùng lịch. */
    protected String createTrip(Session dispatcher, String... orderIds) {
        var start = Instant.now().plus(Duration.ofDays(2L * TRIP_SLOTS.incrementAndGet()));
        return as(dispatcher)
                .body(Map.of(
                        "orderIds",
                        List.of(orderIds),
                        "plannedStartAt",
                        start.toString(),
                        "plannedEndAt",
                        start.plus(Duration.ofHours(8)).toString()))
                .post("/api/v1/trips")
                .then()
                .statusCode(201)
                .extract()
                .path("id");
    }

    protected UUID carrier() {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                        insert into masterdata.carriers (id, company_id, code, name)
                        values (:id, :company, :code, 'Nhà xe Thử')""")
                .param("id", id)
                .param("company", company())
                .param("code", "NX-" + id.toString().substring(0, 8))
                .update();
        return id;
    }

    /** Chuyến thuê ngoài ở {@code DRAFT} (DSP-05). */
    protected String createOutsourcedTrip(Session dispatcher, UUID carrierId, String... orderIds) {
        var start = Instant.now().plus(Duration.ofDays(2L * TRIP_SLOTS.incrementAndGet()));
        return as(dispatcher)
                .body(Map.of(
                        "orderIds",
                        List.of(orderIds),
                        "plannedStartAt",
                        start.toString(),
                        "plannedEndAt",
                        start.plus(Duration.ofHours(8)).toString(),
                        "kind",
                        "OUTSOURCED",
                        "outsource",
                        outsource(carrierId, "51C-999.99")))
                .post("/api/v1/trips")
                .then()
                .statusCode(201)
                .extract()
                .path("id");
    }

    protected static Map<String, Object> outsource(UUID carrierId, String plate) {
        return Map.of(
                "carrierId",
                carrierId.toString(),
                "carrierPlate",
                plate,
                "driverName",
                "Bác Năm",
                "driverPhone",
                "0902000002");
    }

    protected long tripVersion(Session dispatcher, String tripId) {
        return ((Number) as(dispatcher)
                        .get("/api/v1/trips/" + tripId)
                        .then()
                        .statusCode(200)
                        .extract()
                        .path("version"))
                .longValue();
    }

    protected void assign(Session dispatcher, String tripId, Driver driver, UUID vehicleId) {
        as(dispatcher)
                .body(Map.of(
                        "vehicleId", vehicleId.toString(),
                        "driverId", driver.driverId().toString(),
                        "version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/assign")
                .then()
                .statusCode(200);
    }

    /**
     * Gửi chuyến thuê ngoài đang {@code DRAFT} rồi nhập bù đủ mốc cho mọi điểm đến khi hoàn thành (BR-18). Giờ sát hiện
     * tại, cách nhau 1 ms: không trước lúc xuất phát và không rơi vào tương lai.
     */
    @SuppressWarnings("unchecked")
    protected void completeByBackfill(Session dispatcher, String tripId, String photoKey) {
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/dispatch")
                .then()
                .statusCode(200);
        List<Map<String, Object>> stops = as(dispatcher)
                .get("/api/v1/trips/" + tripId)
                .then()
                .statusCode(200)
                .extract()
                .path("stops");
        var events = new ArrayList<Map<String, Object>>();
        for (var stop : stops) {
            String stopId = stop.get("id").toString();
            var task = ((List<Map<String, Object>>) stop.get("tasks")).getFirst();
            events.add(backfill("STOP_ARRIVED", stopId, null, events.size(), Map.of()));
            events.add(backfill("STOP_WORK_STARTED", stopId, null, events.size(), Map.of("handledBy", "WAREHOUSE")));
            events.add(backfill(
                    "TASK_COMPLETED",
                    stopId,
                    task.get("id").toString(),
                    events.size(),
                    Map.of("recipientName", "Chị Sáu", "paperworkCollected", true)));
            events.add(backfill("STOP_DEPARTED", stopId, null, events.size(), Map.of()));
        }
        events.add(backfill("TRIP_COMPLETED", null, null, events.size(), Map.of()));
        as(dispatcher)
                .body(Map.of("reasonCode", "OUTSOURCED", "documentPhotoKeys", List.of(photoKey), "events", events))
                .post("/api/v1/trips/" + tripId + "/backfill-events")
                .then()
                .statusCode(200)
                .body("results.result", everyItem(startsWith("APPLIED")));
    }

    private static Map<String, Object> backfill(
            String type, @Nullable String stopId, @Nullable String stopTaskId, int order, Map<String, Object> payload) {
        var body = new HashMap<String, Object>();
        body.put("eventId", UUID.randomUUID().toString());
        body.put("type", type);
        body.put("stopId", stopId);
        body.put("stopTaskId", stopTaskId);
        body.put("deviceTime", Instant.now().minusSeconds(1).plusMillis(order).toString());
        body.put("payload", payload);
        return body;
    }
}
