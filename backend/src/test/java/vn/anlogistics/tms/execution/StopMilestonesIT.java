package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.shared.FileStorage;

/**
 * Kiểm thử tích hợp bắt đầu chuyến và mốc giờ tại điểm dừng (P11-T01; DRV-04, BR-10, BR-11, BR-14, BR-27, Đ-29, Đ-39).
 */
class StopMilestonesIT extends TripScenario {

    private static final byte[] JPEG_BYTES =
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4};

    @Autowired
    FileStorage storage;

    @Test
    void BR14_BR27_BR10_BR11_startsTripOpensShiftAppliesMilestonesAndSkipReturn() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        UUID vehicleId = vehicle();
        String orderId = order(dispatcher, customer());
        String tripId = createTrip(dispatcher, orderId);
        assign(dispatcher, tripId, driver, vehicleId);
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/dispatch")
                .then()
                .statusCode(200);

        // Cấp đồng ý vị trí để toạ độ được xét BR-10 và lưu event_locations (BR-28)
        as(driver.session())
                .body(Map.of("action", "GRANT", "policyVersion", "1.0"))
                .post("/api/v1/driver/consents")
                .then()
                .statusCode(200);
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(as(driver.session())
                                .get("/api/v1/driver/bootstrap")
                                .then()
                                .statusCode(200)
                                .extract()
                                .<Boolean>path("consent.active"))
                        .isTrue());

        UUID deviceId = UUID.randomUUID();
        Instant t0 = Instant.now();

        // Nhận chuyến
        as(driver.session())
                .body(Map.of(
                        "deviceId",
                        deviceId,
                        "events",
                        List.of(Map.of(
                                "eventId", UUID.randomUUID(),
                                "type", "TRIP_ACCEPTED",
                                "tripId", tripId,
                                "deviceTime", t0.toString(),
                                "payload", Map.of()))))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("APPLIED"));

        // BR-14: thiếu ảnh đồng hồ -> REJECTED
        as(driver.session())
                .body(Map.of(
                        "deviceId",
                        deviceId,
                        "events",
                        List.of(Map.of(
                                "eventId", UUID.randomUUID(),
                                "type", "TRIP_STARTED",
                                "tripId", tripId,
                                "deviceTime", t0.plusSeconds(5).toString(),
                                "payload", Map.of("odometerKm", 15000.5)))))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("REJECTED"))
                .body("results[0].reasonCode", equalTo("ODOMETER_PHOTO_REQUIRED"));

        // Tải ảnh đồng hồ lên kho và bắt đầu chuyến
        String odoKey = "proofs/" + company() + "/2026/12/" + UUID.randomUUID() + ".jpg";
        storage.putObject(FileStorage.Bucket.PROOFS, odoKey, JPEG_BYTES, "image/jpeg");

        as(driver.session())
                .body(Map.of(
                        "deviceId",
                        deviceId,
                        "events",
                        List.of(Map.of(
                                "eventId", UUID.randomUUID(),
                                "type", "TRIP_STARTED",
                                "tripId", tripId,
                                "deviceTime", t0.plusSeconds(10).toString(),
                                "location", Map.of("lat", 10.77, "lon", 106.7, "accuracyM", 10),
                                "payload", Map.of("odometerKm", 15000.5, "odometerPhotoKey", odoKey)))))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("APPLIED"));

        // BR-27: ca đã mở và gắn với chuyến trong shift_trips
        Integer shiftTripCount = jdbc.sql(
                        "select count(*) from execution.shift_trips where company_id = :c and trip_id = :t")
                .param("c", company())
                .param("t", UUID.fromString(tripId))
                .query(Integer.class)
                .single();
        assertThat(shiftTripCount).isEqualTo(1);

        // Đơn chuyển sang PICKING_UP sau khi nhận StopTaskChanged (IN_PROGRESS)
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> as(dispatcher)
                        .get("/api/v1/orders/" + orderId)
                        .then()
                        .statusCode(200)
                        .body("order.status", equalTo("PICKING_UP")));

        List<String> stopIds = as(driver.session())
                .get("/api/v1/driver/trips/" + tripId)
                .then()
                .statusCode(200)
                .body("stops[0].status", equalTo("EN_ROUTE"))
                .extract()
                .path("stops.id");

        String stop1 = stopIds.get(0);
        String stop2 = stopIds.get(1);

        // BR-11: bỏ qua điểm 1 rồi quay lại (Đ-29) -> sang ARRIVED, ngoài vùng địa lý (>200m) gắn cờ geofence_mismatch
        as(driver.session())
                .body(Map.of(
                        "deviceId",
                        deviceId,
                        "events",
                        List.of(
                                Map.of(
                                        "eventId",
                                        UUID.randomUUID(),
                                        "type",
                                        "STOP_SKIPPED",
                                        "tripId",
                                        tripId,
                                        "stopId",
                                        stop1,
                                        "deviceTime",
                                        t0.plusSeconds(20).toString(),
                                        "payload",
                                        Map.of("reasonCode", "GATE_CLOSED")),
                                Map.of(
                                        "eventId", UUID.randomUUID(),
                                        "type", "STOP_ARRIVED",
                                        "tripId", tripId,
                                        "stopId", stop1,
                                        "deviceTime", t0.plusSeconds(30).toString(),
                                        "location", Map.of("lat", 10.80, "lon", 106.75, "accuracyM", 15),
                                        "payload", Map.of()),
                                Map.of(
                                        "eventId",
                                        UUID.randomUUID(),
                                        "type",
                                        "STOP_WORK_STARTED",
                                        "tripId",
                                        tripId,
                                        "stopId",
                                        stop1,
                                        "deviceTime",
                                        t0.plusSeconds(40).toString(),
                                        "payload",
                                        Map.of("handledBy", "WAREHOUSE")))))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("APPLIED"))
                .body("results[1].result", equalTo("APPLIED_WITH_FLAGS"))
                .body("results[1].flags", contains("geofence_mismatch"))
                .body("results[2].result", equalTo("APPLIED"));

        // BR-11: gửi STOP_WORK_STARTED cho điểm 2 khi chưa ARRIVED -> APPLIED_WITH_FLAGS kèm out_of_order
        as(driver.session())
                .body(Map.of(
                        "deviceId",
                        deviceId,
                        "events",
                        List.of(Map.of(
                                "eventId",
                                UUID.randomUUID(),
                                "type",
                                "STOP_WORK_STARTED",
                                "tripId",
                                tripId,
                                "stopId",
                                stop2,
                                "deviceTime",
                                t0.plusSeconds(50).toString(),
                                "payload",
                                Map.of("handledBy", "DRIVER")))))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("APPLIED_WITH_FLAGS"))
                .body("results[0].flags", contains("out_of_order"));
    }
}
