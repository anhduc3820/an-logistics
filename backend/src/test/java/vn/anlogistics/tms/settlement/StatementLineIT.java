package vn.anlogistics.tms.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** P15-T01: dòng bảng kê từ sự kiện và xếp kỳ (RPT-01, BR-23). */
class StatementLineIT extends TripScenario {

    @Test
    void BR23_outsourcedBackfilledTripMaterializesStatementLineAndPeriod() {
        var dispatcher = login("DISPATCHER");
        var accountant = login("ACCOUNTANT");
        UUID customerId = customer();
        UUID carrierId = carrier();
        String orderId = order(dispatcher, customerId);
        String tripId = createOutsourcedTrip(dispatcher, carrierId, orderId);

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

        String docKey = uploadBackfillPhoto(dispatcher, tripId);
        Instant t0 = Instant.now().minus(Duration.ofHours(3));
        var events = List.of(
                backfillEvent("STOP_ARRIVED", tripId, stops.get(0), t0, Map.of()),
                backfillEvent("STOP_WORK_STARTED", tripId, stops.get(0), t0.plusSeconds(300), Map.of()),
                backfillTaskCompleted(tripId, stops.get(0), t0.plusSeconds(900), null),
                backfillEvent("STOP_DEPARTED", tripId, stops.get(0), t0.plusSeconds(1200), Map.of()),
                backfillEvent("STOP_ARRIVED", tripId, stops.get(1), t0.plusSeconds(3600), Map.of()),
                backfillEvent("STOP_WORK_STARTED", tripId, stops.get(1), t0.plusSeconds(3900), Map.of()),
                backfillTaskCompleted(tripId, stops.get(1), t0.plusSeconds(4500), "Anh Nhận"),
                backfillEvent("STOP_DEPARTED", tripId, stops.get(1), t0.plusSeconds(4800), Map.of()),
                Map.of(
                        "eventId", UUID.randomUUID().toString(),
                        "type", "TRIP_COMPLETED",
                        "tripId", tripId,
                        "deviceTime", t0.plusSeconds(5400).toString(),
                        "payload", Map.of()));

        as(dispatcher)
                .body(Map.of("reasonCode", "OUTSOURCED", "documentPhotoKeys", List.of(docKey), "events", events))
                .post("/api/v1/trips/" + tripId + "/backfill-events")
                .then()
                .statusCode(200);

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("select count(*) from settlement.statement_lines where order_id = :orderId")
                                .param("orderId", UUID.fromString(orderId))
                                .query(Long.class)
                                .single()
                        == 1L);

        UUID periodId = as(accountant)
                .queryParam("customerId", customerId)
                .get("/api/v1/settlement/periods")
                .then()
                .statusCode(200)
                .body("total", equalTo(1))
                .extract()
                .jsonPath()
                .getUUID("items[0].id");

        as(accountant)
                .get("/api/v1/settlement/periods/" + periodId + "/lines")
                .then()
                .statusCode(200)
                .body("lines.size()", equalTo(1))
                .body("lines[0].flags", hasItem("backfilled"))
                .body("lines[0].data.outsourced", equalTo(true))
                .body("lines[0].data.vehiclePlate", equalTo("51C-999.99"));
    }

    @Test
    void BR23_closedPeriodAssignsNewCompletedOrderToNextPeriodWithLateEntry() {
        var dispatcher = login("DISPATCHER");
        var accountant = login("ACCOUNTANT");
        UUID customerId = customer();
        LocalDate today = LocalDate.now(vn.anlogistics.tms.shared.BusinessTime.BUSINESS_ZONE);
        LocalDate start = today.withDayOfMonth(1);
        LocalDate end = today.withDayOfMonth(today.lengthOfMonth());

        UUID closedPeriodId = UUID.randomUUID();
        jdbc.sql("""
                        insert into settlement.settlement_periods
                          (id, company_id, customer_id, period_start, period_end, status, current_version)
                        values (:id, :company, :customer, :start, :end, 'CLOSED', 1)""")
                .param("id", closedPeriodId)
                .param("company", company())
                .param("customer", customerId)
                .param("start", java.sql.Date.valueOf(start))
                .param("end", java.sql.Date.valueOf(end))
                .update();

        UUID carrierId = carrier();
        String orderId = order(dispatcher, customerId);
        String tripId = createOutsourcedTrip(dispatcher, carrierId, orderId);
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

        String docKey = uploadBackfillPhoto(dispatcher, tripId);
        Instant t0 = Instant.now().minus(Duration.ofHours(2));
        as(dispatcher)
                .body(Map.of(
                        "reasonCode",
                        "OUTSOURCED",
                        "documentPhotoKeys",
                        List.of(docKey),
                        "events",
                        List.of(
                                backfillTaskCompleted(tripId, stops.get(0), t0, null),
                                backfillTaskCompleted(tripId, stops.get(1), t0.plusSeconds(1200), "Anh B"))))
                .post("/api/v1/trips/" + tripId + "/backfill-events")
                .then()
                .statusCode(200);

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("select period_id from settlement.statement_lines where order_id = :orderId")
                        .param("orderId", UUID.fromString(orderId))
                        .query(UUID.class)
                        .optional()
                        .isPresent());

        UUID assignedPeriodId = jdbc.sql("select period_id from settlement.statement_lines where order_id = :orderId")
                .param("orderId", UUID.fromString(orderId))
                .query(UUID.class)
                .single();
        assertThat(assignedPeriodId).isNotEqualTo(closedPeriodId);

        as(accountant)
                .get("/api/v1/settlement/periods/" + assignedPeriodId + "/lines")
                .then()
                .statusCode(200)
                .body("lines[0].flags", hasItem("late_entry"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> backfillTaskCompleted(
            String tripId, Map<String, Object> stop, Instant at, String recipient) {
        var tasks = (List<Map<String, Object>>) stop.get("tasks");
        var payload = new java.util.LinkedHashMap<String, Object>();
        if (recipient != null) {
            payload.put("recipientName", recipient);
        }
        return Map.of(
                "eventId", UUID.randomUUID().toString(),
                "type", "TASK_COMPLETED",
                "tripId", tripId,
                "stopId", stop.get("id").toString(),
                "stopTaskId", tasks.get(0).get("id").toString(),
                "deviceTime", at.toString(),
                "payload", payload);
    }

    private static Map<String, Object> backfillEvent(
            String type, String tripId, Map<String, Object> stop, Instant at, Map<String, Object> payload) {
        return Map.of(
                "eventId",
                UUID.randomUUID().toString(),
                "type",
                type,
                "tripId",
                tripId,
                "stopId",
                stop.get("id").toString(),
                "deviceTime",
                at.toString(),
                "payload",
                payload);
    }

    private String uploadBackfillPhoto(Session dispatcher, String tripId) {
        byte[] jpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9};
        var upload = as(dispatcher)
                .body(Map.of("contentType", "image/jpeg", "contentLength", jpeg.length))
                .post("/api/v1/trips/" + tripId + "/backfill-uploads")
                .then()
                .statusCode(200)
                .extract();
        String key = upload.path("key");
        String url = upload.path("url");
        Map<String, String> headers = upload.path("headers");
        io.restassured.RestAssured.given()
                .headers(headers)
                .contentType("image/jpeg")
                .body(jpeg)
                .put(url)
                .then()
                .statusCode(200);
        return key;
    }
}
