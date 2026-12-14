package vn.anlogistics.tms.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.shared.FileStorage;

/** P15-T01: dòng bảng kê từ sự kiện và xếp kỳ (RPT-01, BR-23). */
class StatementLineIT extends TripScenario {

    @Autowired
    FileStorage storage;

    @Test
    void BR23_outsourcedBackfilledTripMaterializesStatementLineAndPeriod() {
        var dispatcher = login("DISPATCHER");
        var accountant = login("ACCOUNTANT");
        UUID customerId = customer();
        UUID carrierId = carrier();
        String orderId = order(dispatcher, customerId);
        String tripId = createOutsourcedTrip(dispatcher, carrierId, orderId);

        completeByBackfill(dispatcher, tripId, uploadPhoto());

        await().atMost(Duration.ofSeconds(15))
                .until(() -> jdbc.sql("select count(*) from settlement.statement_lines where order_id = :orderId"
                                        + " and data->>'vehiclePlate' is not null and 'backfilled' = any(flags)")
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
        // cùng cách tính ngày với PeriodAssigner: trước 04:00 còn là ngày hôm trước
        LocalDate today = vn.anlogistics.tms.shared.BusinessTime.businessDate(
                java.time.Instant.now(), java.time.LocalTime.of(4, 0));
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
        completeByBackfill(dispatcher, tripId, uploadPhoto());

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
