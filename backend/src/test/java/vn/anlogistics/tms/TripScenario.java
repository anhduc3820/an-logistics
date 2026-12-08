package vn.anlogistics.tms;

import static io.restassured.RestAssured.given;

import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;

/** Dữ liệu và phiên đăng nhập dùng chung cho kiểm thử tích hợp về chuyến (P09). */
public abstract class TripScenario extends IntegrationTestBase {

    private static final String TEST_PASSWORD = "AnLog!2026#Test";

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
        return new Driver(session, id);
    }

    protected UUID vehicle() {
        UUID type = UUID.randomUUID();
        jdbc.sql("""
                        insert into masterdata.vehicle_types (id, company_id, code, name, kind, payload_kg)
                        values (:id, :company, :code, 'Xe tải 8 tấn', 'TRUCK', 8000)""")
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
        return id;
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
                        orderPoints()))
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

    private static Map<String, Object> point(int seq, String type, String address) {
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

    protected String createTrip(Session dispatcher, String... orderIds) {
        return as(dispatcher)
                .body(Map.of("orderIds", List.of(orderIds)))
                .post("/api/v1/trips")
                .then()
                .statusCode(201)
                .extract()
                .path("id");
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
}
