package vn.anlogistics.tms.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;

import io.restassured.response.Response;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** Chứng từ gốc (P14-T04; DOC-01, BR-20). */
class PaperworkIT extends TripScenario {

    @Test
    void BR20_officeReceivesThenReturnsAndOtherRolesAreForbidden() {
        var dispatcher = login("DISPATCHER");
        var accountant = login("ACCOUNTANT");
        UUID customer = customer();
        jdbc.sql("""
                        update masterdata.customers
                        set paperwork_required = true, paperwork_return_required = true where id = :id""").param("id", customer).update();
        String order = order(dispatcher, customer);
        awaitStatus(order, "NOT_COLLECTED");

        act(dispatcher, order, "receive", 0).then().statusCode(403);
        act(accountant, order, "return-to-customer", 0).then().statusCode(409);
        act(accountant, order, "receive", 0).then().statusCode(200).body("status", equalTo("RECEIVED_BY_OFFICE"));
        act(accountant, order, "return-to-customer", 0).then().statusCode(409);
        act(accountant, order, "return-to-customer", 1)
                .then()
                .statusCode(200)
                .body("status", equalTo("RETURNED_TO_CUSTOMER"));

        assertThat(jdbc.sql("""
                        select a.action from audit.audit_log a join documents.paperwork p on p.id = a.entity_id
                        where p.order_id = :order order by a.id""")
                        .param("order", UUID.fromString(order))
                        .query(String.class)
                        .list())
                .containsExactly(
                        "PAPERWORK_COLLECTED_BY_DRIVER",
                        "PAPERWORK_RECEIVED_BY_OFFICE",
                        "PAPERWORK_RETURNED_TO_CUSTOMER");
    }

    @Test
    void BR20_orderOfCustomerWithoutPaperworkIsNotRequired() {
        var dispatcher = login("DISPATCHER");
        String order = order(dispatcher, customer());

        awaitStatus(order, "NOT_REQUIRED");
        act(login("ACCOUNTANT"), order, "receive", 0).then().statusCode(409);
    }

    @Test
    void DOC01_filtersByOrderCodeAndCreationTimeOnServer() {
        var dispatcher = login("DISPATCHER");
        var accountant = login("ACCOUNTANT");
        UUID customer = customer();
        jdbc.sql("update masterdata.customers set paperwork_required = true where id = :id")
                .param("id", customer)
                .update();
        String order = order(dispatcher, customer);
        String other = order(dispatcher, customer);
        awaitStatus(order, "NOT_COLLECTED");
        awaitStatus(other, "NOT_COLLECTED");
        var code = jdbc.sql("select code from ordering.orders where id = :id")
                .param("id", UUID.fromString(order))
                .query(String.class)
                .single();

        as(accountant)
                .queryParam("orderCode", code.toLowerCase())
                .get("/api/v1/paperwork")
                .then()
                .statusCode(200)
                .body("total", equalTo(1))
                .body("items[0].orderId", equalTo(order));
        as(accountant)
                .queryParam("orderCode", "%")
                .get("/api/v1/paperwork")
                .then()
                .statusCode(200)
                .body("total", equalTo(0));
        as(accountant)
                .queryParam("customerId", customer.toString())
                .queryParam("to", "2000-01-01T00:00:00Z")
                .get("/api/v1/paperwork")
                .then()
                .statusCode(200)
                .body("total", equalTo(0));
        as(accountant)
                .queryParam("customerId", customer.toString())
                .queryParam("from", "2000-01-01T00:00:00Z")
                .get("/api/v1/paperwork")
                .then()
                .statusCode(200)
                .body("total", equalTo(2));
    }

    private void awaitStatus(String order, String status) {
        await().atMost(Duration.ofSeconds(10))
                .until(() -> jdbc.sql("select status from documents.paperwork where order_id = :id")
                        .param("id", UUID.fromString(order))
                        .query(String.class)
                        .optional()
                        .map(status::equals)
                        .orElse(false));
    }

    private Response act(Session session, String order, String verb, long version) {
        return as(session).body(Map.of("version", version)).post("/api/v1/paperwork/" + order + "/" + verb);
    }
}
