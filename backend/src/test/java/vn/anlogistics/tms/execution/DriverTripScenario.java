package vn.anlogistics.tms.execution;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.startsWith;

import io.restassured.response.ValidatableResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.shared.FileStorage;

/** Các bước của tài xế trên một chuyến, gửi như app gửi: từng lô sự kiện, giờ máy tăng dần. */
abstract class DriverTripScenario extends TripScenario {

    private static final byte[] JPEG_BYTES =
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4};

    private static final byte[] PNG_BYTES = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};

    @Autowired
    FileStorage storage;

    private Instant clock = Instant.now();

    protected String startTrip(Session dispatcher, Driver driver, String orderId) {
        String tripId = createTrip(dispatcher, orderId);
        start(dispatcher, driver, tripId);
        return tripId;
    }

    /** Gán xe và tài xế, phát hành, rồi tài xế nhận và bắt đầu chuyến. */
    protected void start(Session dispatcher, Driver driver, String tripId) {
        assign(dispatcher, tripId, driver, vehicle());
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/dispatch")
                .then()
                .statusCode(200);
        send(
                driver,
                List.of(
                        event("TRIP_ACCEPTED", tripId, null, Map.of()),
                        event(
                                "TRIP_STARTED",
                                tripId,
                                null,
                                Map.of("odometerKm", 1000, "odometerPhotoKey", putJpeg()))));
    }

    protected List<Map<String, Object>> stops(Driver driver, String tripId) {
        return as(driver.session())
                .get("/api/v1/driver/trips/" + tripId)
                .then()
                .statusCode(200)
                .extract()
                .path("stops");
    }

    protected List<Map<String, Object>> arrive(String tripId, Map<String, Object> stop) {
        return List.of(
                event("STOP_ARRIVED", tripId, stop, Map.of()),
                event("STOP_WORK_STARTED", tripId, stop, Map.of("handledBy", "WAREHOUSE")));
    }

    /** Đủ bằng chứng khách thử yêu cầu khi giao: hai ảnh, chữ ký và tên người nhận (BR-12). */
    protected List<Map<String, Object>> complete(String tripId, Map<String, Object> stop) {
        return List.of(
                event(
                        "TASK_COMPLETED",
                        tripId,
                        stop,
                        Map.of(
                                "photoKeys",
                                List.of(putJpeg(), putJpeg()),
                                "signatureKey",
                                putPng(),
                                "recipientName",
                                "Người nhận thử")),
                event("STOP_DEPARTED", tripId, stop, Map.of()));
    }

    protected List<Map<String, Object>> notReady(String tripId, Map<String, Object> stop) {
        return List.of(
                event(
                        "TASK_ISSUE_REPORTED",
                        tripId,
                        stop,
                        Map.of(
                                "issueType",
                                "NOT_READY",
                                "reasonCode",
                                "OTHER",
                                "note",
                                "Kho chưa đóng hàng",
                                "photoKeys",
                                List.of(putJpeg()))),
                event("STOP_DEPARTED", tripId, stop, Map.of()));
    }

    protected void reschedulePickup(Session dispatcher, String orderId) {
        reschedule(dispatcher, orderId, "PICKUP");
    }

    /** Hẹn lại điểm đã thất bại; đơn có thêm một lượt mới (BR-05). */
    protected void reschedule(Session dispatcher, String orderId, String pointType) {
        var detail = as(dispatcher)
                .get("/api/v1/orders/" + orderId)
                .then()
                .statusCode(200)
                .extract();
        as(dispatcher)
                .body(Map.of(
                        "pointId",
                        detail.<String>path(
                                "points.find { it.type == '" + pointType + "' && it.status == 'FAILED' }.id"),
                        "reasonCode",
                        "CUSTOMER_REQUESTED",
                        "version",
                        detail.<Integer>path("order.version")))
                .post("/api/v1/orders/" + orderId + "/reschedule")
                .then()
                .statusCode(200);
    }

    protected String pointStatus(String orderId, String type, int attempt) {
        return jdbc.sql("select status from ordering.order_points where order_id = :id and type = :type"
                        + " and attempt_no = :attempt order by seq limit 1")
                .param("id", UUID.fromString(orderId))
                .param("type", type)
                .param("attempt", attempt)
                .query(String.class)
                .single();
    }

    protected void send(Driver driver, List<Map<String, Object>> events) {
        ValidatableResponse response = as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID(), "events", events))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200);
        response.body("results.result", everyItem(startsWith("APPLIED")));
    }

    @SuppressWarnings("unchecked")
    protected Map<String, Object> event(
            String type, String tripId, @Nullable Map<String, Object> stop, Map<String, Object> payload) {
        clock = clock.plusSeconds(1);
        var event = new HashMap<String, Object>();
        event.put("eventId", UUID.randomUUID());
        event.put("type", type);
        event.put("tripId", tripId);
        event.put("stopId", stop == null ? null : stop.get("id"));
        event.put(
                "stopTaskId",
                stop == null || !type.startsWith("TASK_")
                        ? null
                        : ((List<Map<String, Object>>) stop.get("tasks"))
                                .getFirst()
                                .get("id"));
        event.put("deviceTime", clock.toString());
        event.put("payload", payload);
        return event;
    }

    protected void awaitOrder(Session dispatcher, String orderId, String status) {
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> as(dispatcher)
                        .get("/api/v1/orders/" + orderId)
                        .then()
                        .statusCode(200)
                        .body("order.status", equalTo(status)));
    }

    protected int statementLines(String orderId) {
        return jdbc.sql("select count(*) from settlement.statement_lines where order_id = :id")
                .param("id", UUID.fromString(orderId))
                .query(Integer.class)
                .single();
    }

    protected String putJpeg() {
        return putJpeg(proofKey(".jpg"));
    }

    protected String putJpeg(String key) {
        return put(key, JPEG_BYTES, "image/jpeg");
    }

    private String putPng() {
        return put(proofKey(".png"), PNG_BYTES, "image/png");
    }

    private String proofKey(String extension) {
        return "proofs/" + company() + "/2026/12/" + UUID.randomUUID() + extension;
    }

    private String put(String key, byte[] bytes, String contentType) {
        storage.putObject(FileStorage.Bucket.PROOFS, key, bytes, contentType);
        return key;
    }
}
