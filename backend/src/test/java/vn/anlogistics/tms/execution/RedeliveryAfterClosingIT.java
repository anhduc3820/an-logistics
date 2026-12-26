package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TC-401-I2 (ENG-401): giao thất bại, chốt kỳ, rồi mới giao lại xong. */
class RedeliveryAfterClosingIT extends DriverTripScenario {

    @Test
    void DR03_redeliveryFinishedAfterClosingLeavesOneOpenDiscrepancy() {
        var dispatcher = login("DISPATCHER");
        var accountant = login("ACCOUNTANT");
        var driver = driver();
        String orderId = order(dispatcher, customer());
        String firstTrip = startTrip(dispatcher, driver, orderId);
        var stops = stops(driver, firstTrip);
        send(driver, arrive(firstTrip, stops.get(0)));
        send(driver, complete(firstTrip, stops.get(0)));
        send(driver, List.of(event("STOP_ARRIVED", firstTrip, stops.get(1), Map.of())));
        send(
                driver,
                List.of(event(
                        "TASK_FAILED",
                        firstTrip,
                        stops.get(1),
                        Map.of(
                                "reasonCode",
                                "WRONG_ADDRESS",
                                "failureParty",
                                "CUSTOMER",
                                "note",
                                "Sai địa chỉ",
                                "photoKeys",
                                List.of(putJpeg())))));
        awaitOrder(dispatcher, orderId, "FAILED");
        await().atMost(Duration.ofSeconds(15)).until(() -> statementLines(orderId) == 1);

        reschedule(dispatcher, orderId, "DELIVERY");
        String secondTrip = createOutsourcedTrip(dispatcher, carrier(), orderId);
        UUID periodId = jdbc.sql("select period_id from settlement.statement_lines where order_id = :id")
                .param("id", UUID.fromString(orderId))
                .query(UUID.class)
                .single();
        // TC-407-I1: đơn đã lên bảng kê đang được giao lại, phải xác nhận mới chốt được (DR-03, Đ-71)
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(() -> as(accountant)
                        .get("/api/v1/settlement/periods/" + periodId + "/readiness")
                        .then()
                        .statusCode(200)
                        .body("findings.find { it.code == 'ORDER_NOT_FINAL' }.orders.orderId", hasItem(orderId)));
        List<String> acknowledged = as(accountant)
                .get("/api/v1/settlement/periods/" + periodId + "/readiness")
                .path("findings.code");
        String checksum = as(accountant)
                .body(Map.of("version", 0, "acknowledgedWarnings", acknowledged))
                .post("/api/v1/settlement/periods/" + periodId + "/close")
                .then()
                .statusCode(200)
                .extract()
                .path("version.checksum");
        String closedLine = lineData(orderId);

        completeByBackfill(dispatcher, secondTrip, putJpeg());

        String secondCode = jdbc.sql("select code from dispatch.trips where id = :id")
                .param("id", UUID.fromString(secondTrip))
                .query(String.class)
                .single();
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(() -> assertThat(jdbc.sql("""
                                        select changed_fields::text from settlement.period_discrepancies
                                        where order_id = :id and status = 'OPEN'""")
                                .param("id", UUID.fromString(orderId))
                                .query(String.class)
                                .list())
                        .singleElement()
                        .asString()
                        .contains("\"orderStatus\"", "\"trips\"", secondCode)
                        .doesNotContain("Chị Sáu", "Người nhận thử"));
        assertThat(lineData(orderId)).isEqualTo(closedLine);
        assertThat(jdbc.sql("select checksum from settlement.statement_versions where period_id = :id")
                        .param("id", periodId)
                        .query(String.class)
                        .single())
                .isEqualTo(checksum);
    }

    private String lineData(String orderId) {
        return jdbc.sql("select data::text || version from settlement.statement_lines where order_id = :id")
                .param("id", UUID.fromString(orderId))
                .query(String.class)
                .single();
    }
}
