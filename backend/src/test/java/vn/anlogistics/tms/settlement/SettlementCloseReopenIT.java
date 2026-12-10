package vn.anlogistics.tms.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.shared.FileStorage;

/** P15-T03: chốt kỳ có phiên bản bất biến, khoá đơn/chuyến, mở lại kỳ và so sánh phiên bản (RPT-02, BR-24, BR-25). */
class SettlementCloseReopenIT extends TripScenario {

    @Autowired
    FileStorage storage;

    @Test
    void BR24_BR25_closeBlocksOrderAndTripEdits_versionIsImmutable_reopenByDirectorCreatesVersion2AndDiffWorks() {
        var dispatcher = login("DISPATCHER");
        var accountant = login("ACCOUNTANT");
        var director = login("DIRECTOR");
        UUID customerId = customer();
        UUID carrierId = carrier();

        String orderId = order(dispatcher, customerId);
        String tripId = createOutsourcedTrip(dispatcher, carrierId, orderId);
        completeOutsourcedTrip(dispatcher, tripId);
        jdbc.sql("update dispatch.trips set odometer_start_km = 100.0, odometer_end_km = 200.0 where id = :id")
                .param("id", UUID.fromString(tripId))
                .update();

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("select count(*) from settlement.statement_lines where order_id = :orderId"
                                        + " and data->>'vehiclePlate' is not null and 'backfilled' = any(flags)")
                                .param("orderId", UUID.fromString(orderId))
                                .query(Long.class)
                                .single()
                        == 1L);

        UUID periodId = jdbc.sql("select period_id from settlement.statement_lines where order_id = :orderId")
                .param("orderId", UUID.fromString(orderId))
                .query(UUID.class)
                .single();

        // Chốt kỳ lần 1 -> phiên bản 1
        String v1Checksum = as(accountant)
                .body(Map.of("version", 0))
                .post("/api/v1/settlement/periods/" + periodId + "/close")
                .then()
                .statusCode(200)
                .body("period.status", equalTo("CLOSED"))
                .body("period.currentVersion", equalTo(1))
                .body("version.versionNo", equalTo(1))
                .extract()
                .path("version.checksum");

        // RPT-01: kế toán ghi ngày khách xác nhận, rồi xuất phiên bản đã chốt ra Excel và PDF
        as(accountant)
                .body(Map.of("version", 1, "confirmedOn", "2026-12-05", "confirmedBy", "Kế toán khách"))
                .post("/api/v1/settlement/periods/" + periodId + "/customer-confirmation")
                .then()
                .statusCode(200)
                .body("customerConfirmedOn", equalTo("2026-12-05"));
        for (String format : List.of("xlsx", "pdf")) {
            String jobId = as(accountant)
                    .get("/api/v1/settlement/periods/" + periodId + "/export?format=" + format)
                    .then()
                    .statusCode(200)
                    .body("status", equalTo("DONE"))
                    .extract()
                    .path("jobId");
            as(accountant)
                    .get("/api/v1/exports/" + jobId)
                    .then()
                    .statusCode(200)
                    .body("status", equalTo("DONE"));
        }

        // BR24_versionIsImmutable: UPDATE và DELETE trên statement_versions bị trigger/DB từ chối
        assertThatThrownBy(
                        () -> jdbc.sql("update settlement.statement_versions set line_count = 99 where period_id = :p")
                                .param("p", periodId)
                                .update())
                .isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> jdbc.sql("delete from settlement.statement_versions where period_id = :p")
                        .param("p", periodId)
                        .update())
                .isInstanceOf(DataAccessException.class);

        // Chờ PeriodClosed khoá đơn và chuyến
        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("select cardinality(locked_period_ids) from ordering.orders where id = :id")
                                        .param("id", UUID.fromString(orderId))
                                        .query(Integer.class)
                                        .single()
                                == 1
                        && jdbc.sql("select cardinality(locked_period_ids) from dispatch.trips where id = :id")
                                        .param("id", UUID.fromString(tripId))
                                        .query(Integer.class)
                                        .single()
                                == 1);

        // BR24_closedPeriodBlocksOrderEdit: sửa đơn thuộc kỳ đã chốt -> 422 PERIOD_CLOSED
        long orderVer = ((Number) as(dispatcher)
                        .get("/api/v1/orders/" + orderId)
                        .then()
                        .statusCode(200)
                        .extract()
                        .path("order.version"))
                .longValue();
        as(dispatcher)
                .body(Map.of(
                        "sourceChannel", "PHONE",
                        "notes", "Thử sửa sau khi chốt",
                        "points", orderPoints(),
                        "reasonCode", "DATA_ENTRY_ERROR",
                        "version", orderVer))
                .put("/api/v1/orders/" + orderId)
                .then()
                .statusCode(422)
                .body("code", equalTo("PERIOD_CLOSED"));

        // BR24_closedPeriodBlocksTripCorrection: sửa số liệu chuyến thuộc kỳ đã chốt -> 422 PERIOD_CLOSED
        as(dispatcher)
                .body(Map.of(
                        "field",
                        "ODOMETER_END",
                        "newValue",
                        "205.0",
                        "reasonCode",
                        "ODOMETER_MISREAD",
                        "reasonText",
                        "Đọc nhầm đồng hồ"))
                .post("/api/v1/trips/" + tripId + "/corrections")
                .then()
                .statusCode(422)
                .body("code", equalTo("PERIOD_CLOSED"));

        // Kế toán đề nghị mở lại kỳ (BR-25)
        String reopenReqId = as(accountant)
                .body(Map.of("version", 2, "reasonCode", "DATA_ERROR", "reasonText", "Bổ sung số liệu km"))
                .post("/api/v1/settlement/periods/" + periodId + "/reopen-requests")
                .then()
                .statusCode(201)
                .body("status", equalTo("PENDING"))
                .extract()
                .path("id");

        // BR25_requesterCannotApprove: Kế toán không có quyền duyệt (403); ràng buộc DB cũng chặn decided_by =
        // created_by
        as(accountant)
                .body(Map.of("version", 0))
                .post("/api/v1/settlement/reopen-requests/" + reopenReqId + "/approve")
                .then()
                .statusCode(403);

        assertThatThrownBy(() ->
                        jdbc.sql("""
                        update settlement.period_reopen_requests set decided_by = created_by where id = :id""").param("id", UUID.fromString(reopenReqId)).update())
                .isInstanceOf(DataAccessException.class);

        // Ban giám đốc duyệt mở lại -> OPEN và mở khoá đơn/chuyến
        as(director)
                .body(Map.of("version", 0, "decisionNote", "Đồng ý mở lại"))
                .post("/api/v1/settlement/reopen-requests/" + reopenReqId + "/approve")
                .then()
                .statusCode(200)
                .body("status", equalTo("APPROVED"));

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("select cardinality(locked_period_ids) from dispatch.trips where id = :id")
                                .param("id", UUID.fromString(tripId))
                                .query(Integer.class)
                                .single()
                        == 0);

        // Sửa số liệu chuyến dưới ngưỡng (200 -> 208) -> dòng bảng kê mang cờ edited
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
                .statusCode(201);

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql(
                                "select 'edited' = any(flags) from settlement.statement_lines where order_id = :id")
                        .param("id", UUID.fromString(orderId))
                        .query(Boolean.class)
                        .single());

        // BR25_reopenAndCloseCreatesNextVersion & BR25_oldVersionUnchanged
        long openVersion = jdbc.sql("select version from settlement.settlement_periods where id = :id")
                .param("id", periodId)
                .query(Long.class)
                .single();

        as(accountant)
                .body(Map.of("version", openVersion))
                .post("/api/v1/settlement/periods/" + periodId + "/close")
                .then()
                .statusCode(200)
                .body("period.currentVersion", equalTo(2))
                .body("version.versionNo", equalTo(2));

        // Phiên bản 1 giữ nguyên checksum cũ
        String v1ChecksumAfter =
                jdbc.sql("""
                        select checksum from settlement.statement_versions
                        where period_id = :p and version_no = 1""").param("p", periodId).query(String.class).single();
        assertThat(v1ChecksumAfter).isEqualTo(v1Checksum);

        // Xem danh sách phiên bản và so sánh phiên bản 1 với 2
        as(accountant)
                .get("/api/v1/settlement/periods/" + periodId + "/versions")
                .then()
                .statusCode(200)
                .body("size()", equalTo(2));

        as(accountant)
                .get("/api/v1/settlement/periods/" + periodId + "/versions/1/diff/2")
                .then()
                .statusCode(200)
                .body("changedCount", equalTo(1));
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
