package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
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
 * Kiểm thử tích hợp hoàn thành việc tại điểm và bằng chứng BR-12 (P11-T03; DRV-05, Đ-03, Đ-07, Đ-24): kiểm yêu cầu đã
 * chép lúc gửi chuyến (khách đổi yêu cầu sau khi gửi không ảnh hưởng chuyến đang chạy), ghi {@code execution.proofs},
 * cập nhật trạng thái đơn sang {@code DONE}.
 */
class TaskCompletedIT extends TripScenario {

    private static final byte[] JPEG_BYTES =
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4};
    private static final byte[] PNG_BYTES =
            new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 5, 6, 7, 8};

    @Autowired
    FileStorage storage;

    @Test
    void BR12_usesRequirementCopiedAtDispatchAndCompletesOrderWithProofs() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        UUID vehicleId = vehicle();
        // customer() trong TripScenario có delivery_min_photos = 2, signature_required = true, recipient_name_required
        // = true
        UUID customerId = customer();
        String orderId = order(dispatcher, customerId);
        String tripId = createTrip(dispatcher, orderId);
        assign(dispatcher, tripId, driver, vehicleId);
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/dispatch")
                .then()
                .statusCode(200);

        // Đổi yêu cầu bằng chứng của khách ở masterdata sau khi đã gửi chuyến (tăng lên 5 ảnh + yêu cầu ảnh biên bản):
        // chuyến đã gửi phải giữ nguyên yêu cầu cũ đã chép vào stop_tasks (2 ảnh + chữ ký + tên người nhận, Đ-24)
        jdbc.sql("""
                        update masterdata.customers
                        set delivery_min_photos = 5, document_photo_required = true
                        where id = :id""").param("id", customerId).update();

        var tripView = as(driver.session())
                .get("/api/v1/driver/trips/" + tripId)
                .then()
                .statusCode(200)
                .extract();
        String pickupStopId = tripView.path("stops[0].id");
        String pickupTaskId = tripView.path("stops[0].tasks[0].id");
        String deliveryStopId = tripView.path("stops[1].id");
        String deliveryTaskId = tripView.path("stops[1].tasks[0].id");

        String odoKey = putJpeg();
        String delPhoto1 = putJpeg();
        String delPhoto2 = putJpeg();
        String sigKey = putPng();

        UUID deviceId = UUID.randomUUID();
        Instant t0 = Instant.now();

        // Nhận chuyến -> Bắt đầu -> Xong điểm lấy (pickup_min_photos = 0) -> Đến & bắt đầu làm điểm giao
        as(driver.session())
                .body(Map.of(
                        "deviceId",
                        deviceId,
                        "events",
                        List.of(
                                Map.of(
                                        "eventId", UUID.randomUUID(),
                                        "type", "TRIP_ACCEPTED",
                                        "tripId", tripId,
                                        "deviceTime", t0.toString(),
                                        "payload", Map.of()),
                                Map.of(
                                        "eventId", UUID.randomUUID(),
                                        "type", "TRIP_STARTED",
                                        "tripId", tripId,
                                        "deviceTime", t0.plusSeconds(5).toString(),
                                        "payload", Map.of("odometerKm", 1000.0, "odometerPhotoKey", odoKey)),
                                Map.of(
                                        "eventId",
                                        UUID.randomUUID(),
                                        "type",
                                        "STOP_ARRIVED",
                                        "tripId",
                                        tripId,
                                        "stopId",
                                        pickupStopId,
                                        "deviceTime",
                                        t0.plusSeconds(10).toString(),
                                        "payload",
                                        Map.of()),
                                Map.of(
                                        "eventId",
                                        UUID.randomUUID(),
                                        "type",
                                        "STOP_WORK_STARTED",
                                        "tripId",
                                        tripId,
                                        "stopId",
                                        pickupStopId,
                                        "deviceTime",
                                        t0.plusSeconds(15).toString(),
                                        "payload",
                                        Map.of("handledBy", "WAREHOUSE")),
                                Map.of(
                                        "eventId",
                                        UUID.randomUUID(),
                                        "type",
                                        "TASK_COMPLETED",
                                        "tripId",
                                        tripId,
                                        "stopId",
                                        pickupStopId,
                                        "stopTaskId",
                                        pickupTaskId,
                                        "deviceTime",
                                        t0.plusSeconds(20).toString(),
                                        "payload",
                                        Map.of("photoKeys", List.of())),
                                Map.of(
                                        "eventId",
                                        UUID.randomUUID(),
                                        "type",
                                        "STOP_DEPARTED",
                                        "tripId",
                                        tripId,
                                        "stopId",
                                        pickupStopId,
                                        "deviceTime",
                                        t0.plusSeconds(25).toString(),
                                        "payload",
                                        Map.of()),
                                Map.of(
                                        "eventId",
                                        UUID.randomUUID(),
                                        "type",
                                        "STOP_ARRIVED",
                                        "tripId",
                                        tripId,
                                        "stopId",
                                        deliveryStopId,
                                        "deviceTime",
                                        t0.plusSeconds(30).toString(),
                                        "payload",
                                        Map.of()),
                                Map.of(
                                        "eventId",
                                        UUID.randomUUID(),
                                        "type",
                                        "STOP_WORK_STARTED",
                                        "tripId",
                                        tripId,
                                        "stopId",
                                        deliveryStopId,
                                        "deviceTime",
                                        t0.plusSeconds(35).toString(),
                                        "payload",
                                        Map.of("handledBy", "DRIVER")))))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200);

        // BR-12: gửi thiếu ảnh (chỉ 1 ảnh khi yêu cầu chép là 2) -> REJECTED kèm reasonCode = PROOF_REQUIRED, không lưu
        // driver_events
        UUID retryableEventId = UUID.randomUUID();
        as(driver.session())
                .body(Map.of(
                        "deviceId",
                        deviceId,
                        "events",
                        List.of(Map.of(
                                "eventId", retryableEventId,
                                "type", "TASK_COMPLETED",
                                "tripId", tripId,
                                "stopId", deliveryStopId,
                                "stopTaskId", deliveryTaskId,
                                "deviceTime", t0.plusSeconds(40).toString(),
                                "payload",
                                        Map.of(
                                                "recipientName",
                                                "Anh Tư",
                                                "photoKeys",
                                                List.of(delPhoto1),
                                                "signatureKey",
                                                sigKey)))))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("REJECTED"))
                .body("results[0].reasonCode", equalTo("PROOF_REQUIRED"));

        // Gửi lại CÙNG eventId với đủ 2 ảnh + chữ ký + tên người nhận (dù khách đã đổi lên 5 ảnh sau lúc gửi): APPLIED!
        as(driver.session())
                .body(Map.of(
                        "deviceId",
                        deviceId,
                        "events",
                        List.of(Map.of(
                                "eventId", retryableEventId,
                                "type", "TASK_COMPLETED",
                                "tripId", tripId,
                                "stopId", deliveryStopId,
                                "stopTaskId", deliveryTaskId,
                                "deviceTime", t0.plusSeconds(40).toString(),
                                "payload",
                                        Map.of(
                                                "recipientName",
                                                "Anh Tư",
                                                "photoKeys",
                                                List.of(delPhoto1, delPhoto2),
                                                "signatureKey",
                                                sigKey,
                                                "paperworkCollected",
                                                true,
                                                "captureFallbackKeys",
                                                List.of(delPhoto2))))))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("APPLIED"));

        Integer proofCount = jdbc.sql("select count(*) from execution.proofs where event_id = :e")
                .param("e", retryableEventId)
                .query(Integer.class)
                .single();
        assertThat(proofCount).isEqualTo(3);

        Integer fallbackCount = jdbc.sql(
                        "select count(*) from execution.proofs where event_id = :e and capture_fallback = true")
                .param("e", retryableEventId)
                .query(Integer.class)
                .single();
        assertThat(fallbackCount).isEqualTo(1);

        // Đơn chuyển sang DONE
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> as(dispatcher)
                        .get("/api/v1/orders/" + orderId)
                        .then()
                        .statusCode(200)
                        .body("order.status", equalTo("DONE")));
    }

    private String putJpeg() {
        String key = "proofs/" + company() + "/2026/12/" + UUID.randomUUID() + ".jpg";
        storage.putObject(FileStorage.Bucket.PROOFS, key, JPEG_BYTES, "image/jpeg");
        return key;
    }

    private String putPng() {
        String key = "proofs/" + company() + "/2026/12/" + UUID.randomUUID() + ".png";
        storage.putObject(FileStorage.Bucket.PROOFS, key, PNG_BYTES, "image/png");
        return key;
    }
}
