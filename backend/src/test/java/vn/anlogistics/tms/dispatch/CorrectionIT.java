package vn.anlogistics.tms.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.shared.FileStorage;

/** P15-T02: sửa số liệu sau hoàn thành chuyến và duyệt vượt ngưỡng (DSP-01, RPT-01, BR-22, Đ-05, Đ-15). */
class CorrectionIT extends TripScenario {

    @Autowired
    FileStorage storage;

    @Test
    void BR22_underThresholdAppliesImmediatelyAndOverThresholdNeedsAccountantApproval_selfApprovalForbidden() {
        var dispatcher = login("DISPATCHER");
        var accountant = login("ACCOUNTANT");
        UUID customerId = customer();
        UUID carrierId = carrier();
        String orderId = order(dispatcher, customerId);
        String tripId = createOutsourcedTrip(dispatcher, carrierId, orderId);

        completeOutsourcedTrip(dispatcher, tripId);
        jdbc.sql("update dispatch.trips set odometer_start_km = 100.0, odometer_end_km = 200.0 where id = :id")
                .param("id", UUID.fromString(tripId))
                .update();

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("select count(*) from settlement.statement_lines where order_id = :orderId")
                                .param("orderId", UUID.fromString(orderId))
                                .query(Long.class)
                                .single()
                        == 1L);

        // 1. BR22_requiresReason: thiếu lý do -> 422 REASON_REQUIRED
        as(dispatcher)
                .body(Map.of("field", "ODOMETER_END", "newValue", "205.0"))
                .post("/api/v1/trips/" + tripId + "/corrections")
                .then()
                .statusCode(422)
                .body("code", equalTo("REASON_REQUIRED"));

        // 2. BR22_underThresholdAppliesImmediately: đổi từ 200 -> 208 (lệch 8% <= 10%) -> APPLIED ngay
        as(dispatcher)
                .body(Map.of(
                        "field",
                        "ODOMETER_END",
                        "newValue",
                        "208.0",
                        "reasonCode",
                        "ODOMETER_MISREAD",
                        "reasonText",
                        "Đọc nhầm đồng hồ"))
                .post("/api/v1/trips/" + tripId + "/corrections")
                .then()
                .statusCode(201)
                .body("status", equalTo("APPLIED"));

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql(
                                "select 'edited' = any(flags) from settlement.statement_lines where order_id = :orderId")
                        .param("orderId", UUID.fromString(orderId))
                        .query(Boolean.class)
                        .single());

        // 3. BR22_overThresholdNeedsApproval: đổi 208 -> 250 (> 10%) -> PENDING_APPROVAL + WorkItem EDIT_APPROVAL
        String correctionId = as(dispatcher)
                .body(Map.of(
                        "field",
                        "ODOMETER_END",
                        "newValue",
                        "250.0",
                        "reasonCode",
                        "ODOMETER_MISREAD",
                        "reasonText",
                        "Đọc nhầm đồng hồ"))
                .post("/api/v1/trips/" + tripId + "/corrections")
                .then()
                .statusCode(201)
                .body("status", equalTo("PENDING_APPROVAL"))
                .extract()
                .path("id");

        assertThat(jdbc.sql("""
                        select count(*) from dispatch.work_items
                        where type = 'EDIT_APPROVAL' and source_ref_id = :id and status = 'OPEN'""")
                        .param("id", UUID.fromString(correctionId))
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);

        as(accountant)
                .queryParam("status", "PENDING_APPROVAL")
                .get("/api/v1/corrections")
                .then()
                .statusCode(200)
                .body("items.id", hasItem(correctionId));

        // 4. BR22_selfApprovalForbidden: ràng buộc DB không cho decided_by = created_by (Đ-15)
        assertThatThrownBy(() ->
                        jdbc.sql("""
                        update dispatch.corrections set decided_by = created_by where id = :id""").param("id", UUID.fromString(correctionId)).update())
                .isInstanceOf(DataIntegrityViolationException.class);

        // 5. Kế toán (người khác) duyệt -> APPLIED, đóng WorkItem, tính lại dữ kiện revision + 1
        as(accountant)
                .body(Map.of("version", 0, "decisionNote", "Khớp biên bản đồng hồ"))
                .post("/api/v1/corrections/" + correctionId + "/approve")
                .then()
                .statusCode(200)
                .body("status", equalTo("APPLIED"));

        assertThat(jdbc.sql("select status from dispatch.work_items where source_ref_id = :id")
                        .param("id", UUID.fromString(correctionId))
                        .query(String.class)
                        .single())
                .isEqualTo("CLOSED");

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("""
                                select coalesce(max(revision), 0) from execution.billable_facts
                                where trip_id = :tripId""")
                                .param("tripId", UUID.fromString(tripId))
                                .query(Integer.class)
                                .single()
                        >= 2);
    }

    @Test
    void BR22_blockedWhenPeriodClosed() {
        var dispatcher = login("DISPATCHER");
        UUID customerId = customer();
        UUID carrierId = carrier();
        String orderId = order(dispatcher, customerId);
        String tripId = createOutsourcedTrip(dispatcher, carrierId, orderId);

        completeOutsourcedTrip(dispatcher, tripId);
        jdbc.sql("update dispatch.trips set locked_period_ids = array[:periodId]::uuid[] where id = :id")
                .param("periodId", UUID.randomUUID())
                .param("id", UUID.fromString(tripId))
                .update();

        as(dispatcher)
                .body(Map.of(
                        "field",
                        "ODOMETER_END",
                        "newValue",
                        "150.0",
                        "reasonCode",
                        "ODOMETER_MISREAD",
                        "reasonText",
                        "Đọc nhầm đồng hồ"))
                .post("/api/v1/trips/" + tripId + "/corrections")
                .then()
                .statusCode(422)
                .body("code", equalTo("PERIOD_CLOSED"));
    }

    @SuppressWarnings("unchecked")
    private void completeOutsourcedTrip(Session dispatcher, String tripId) {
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

        String key = uploadPhoto();

        Instant t0 = Instant.now().minus(Duration.ofHours(2));
        var t1 = ((List<Map<String, Object>>) stops.get(0).get("tasks")).get(0);
        var t2 = ((List<Map<String, Object>>) stops.get(1).get("tasks")).get(0);
        var events = List.of(
                Map.of(
                        "eventId", UUID.randomUUID().toString(),
                        "type", "TASK_COMPLETED",
                        "tripId", tripId,
                        "stopId", stops.get(0).get("id").toString(),
                        "stopTaskId", t1.get("id").toString(),
                        "deviceTime", t0.toString(),
                        "payload", Map.of()),
                Map.of(
                        "eventId", UUID.randomUUID().toString(),
                        "type", "TASK_COMPLETED",
                        "tripId", tripId,
                        "stopId", stops.get(1).get("id").toString(),
                        "stopTaskId", t2.get("id").toString(),
                        "deviceTime", t0.plusSeconds(1800).toString(),
                        "payload", Map.of("recipientName", "Người nhận")),
                Map.of(
                        "eventId", UUID.randomUUID().toString(),
                        "type", "TRIP_COMPLETED",
                        "tripId", tripId,
                        "deviceTime", t0.plusSeconds(2400).toString(),
                        "payload", Map.of()));
        as(dispatcher)
                .body(Map.of("reasonCode", "OUTSOURCED", "documentPhotoKeys", List.of(key), "events", events))
                .post("/api/v1/trips/" + tripId + "/backfill-events")
                .then()
                .statusCode(200);
    }

    private String uploadPhoto() {
        String key = "proofs/" + company() + "/2026/12/" + UUID.randomUUID() + ".jpg";
        storage.putObject(
                FileStorage.Bucket.PROOFS,
                key,
                new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9},
                "image/jpeg");
        return key;
    }
}
