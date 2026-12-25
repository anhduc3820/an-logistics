package vn.anlogistics.tms.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

import io.restassured.response.ValidatableResponse;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** TC-402-I1 (ENG-402): xem, báo và xử lý thay đổi đến sau khi chốt kỳ (BR-24, Đ-68). */
class PeriodDiscrepancyIT extends LateChangeScenario {

    @Test
    void BR24_accountantIsToldOnceAndIgnoresWithANote() {
        var dispatcher = login("DISPATCHER");
        var accountant = login("ACCOUNTANT");
        var trip = billedTrip(dispatcher);
        closePeriod(accountant, trip.periodId());
        var facts = lastFacts(trip.tripId());

        publish(withKm(facts, 2, "150"));
        String id = open(accountant, trip.periodId())
                .body("total", equalTo(1))
                .body("items[0].orderId", equalTo(trip.orderId()))
                .body("items[0].orderCode", notNullValue())
                .body("items[0].customerName", equalTo("Công ty Gạo Thử"))
                .body("items[0].periodVersion", equalTo(1))
                .body("items[0].changes.field", equalTo(List.of("totalKm")))
                .body("items[0].changes[0].after", equalTo("150"))
                .body("items[0].version", equalTo(0))
                .extract()
                .path("items[0].id");
        publish(withKm(facts, 3, "160"));
        assertThat(notifications(accountant, trip.periodId())).isEqualTo(1);

        ignore(accountant, id, 0, "Khách đã đồng ý").statusCode(409).body("code", equalTo("VERSION_CONFLICT"));
        ignore(accountant, id, 1, null).statusCode(422).body("code", equalTo("REASON_REQUIRED"));
        ignore(accountant, id, 1, "  ").statusCode(422).body("errors.field", hasItem("note"));
        ignore(accountant, UUID.randomUUID().toString(), 0, "Không có").statusCode(404);
        ignore(accountant, id, 1, "Khách đã đồng ý")
                .statusCode(200)
                .body("status", equalTo("IGNORED"))
                .body("note", equalTo("Khách đã đồng ý"))
                .body("resolvedBy", equalTo(accountant.userId().toString()));
        ignore(accountant, id, 2, "Lần nữa").statusCode(409).body("code", equalTo("INVALID_STATE_TRANSITION"));

        open(accountant, trip.periodId()).body("total", equalTo(0));
        assertThat(jdbc.sql("""
                                select count(*) from audit.audit_log
                                where action = 'PERIOD_DISCREPANCY_IGNORED' and entity_id = :period
                                  and actor_user_id = :actor""")
                        .param("period", trip.periodId())
                        .param("actor", accountant.userId())
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void BR25_reopeningThePeriodResolvesItsDiscrepancies() {
        var dispatcher = login("DISPATCHER");
        var accountant = login("ACCOUNTANT");
        var trip = billedTrip(dispatcher);
        closePeriod(accountant, trip.periodId());
        publish(withKm(lastFacts(trip.tripId()), 2, "150"));
        String id = open(accountant, trip.periodId()).extract().path("items[0].id");

        reopenPeriod(accountant, login("DIRECTOR"), trip.periodId());

        open(accountant, trip.periodId()).body("total", equalTo(0));
        ignore(accountant, id, 0, "Muộn rồi").statusCode(409).body("code", equalTo("INVALID_STATE_TRANSITION"));
        as(accountant)
                .get("/api/v1/settlement/discrepancies?status=RESOLVED&periodId=" + trip.periodId())
                .then()
                .statusCode(200)
                .body("total", equalTo(1))
                .body("items[0].id", equalTo(id));
        assertThat(jdbc.sql("select (data->>'totalKm')::numeric from settlement.statement_lines where order_id = :id")
                        .param("id", UUID.fromString(trip.orderId()))
                        .query(java.math.BigDecimal.class)
                        .single())
                .isEqualByComparingTo("150");
    }

    private ValidatableResponse open(Session accountant, UUID periodId) {
        return as(accountant)
                .get("/api/v1/settlement/discrepancies?status=OPEN&periodId=" + periodId)
                .then()
                .statusCode(200);
    }

    private ValidatableResponse ignore(Session accountant, String id, long version, @Nullable String note) {
        var body = new HashMap<String, Object>();
        body.put("version", version);
        body.put("note", note);
        return as(accountant)
                .body(body)
                .post("/api/v1/settlement/discrepancies/" + id + "/ignore")
                .then();
    }

    private long notifications(Session user, UUID periodId) {
        awaitListeners(periodId);
        return jdbc.sql("""
                        select count(*) from notification.notifications
                        where user_id = :user and type = 'PERIOD_DISCREPANCY_DETECTED' and ref_id = :period""")
                .param("user", user.userId())
                .param("period", periodId)
                .query(Long.class)
                .single();
    }
}
