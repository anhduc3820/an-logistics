package vn.anlogistics.tms.audit;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;

import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.TestWebSecurityConfig;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;

/**
 * PLT-04: {@code GET /audit-log} lọc theo đối tượng, người, thời gian; chỉ có {@code audit.read.settlement} thì chỉ
 * thấy phần đối soát (tab 4, tab 7 § Quyền, Đ-11, Đ-29). Mỗi ca dùng người thực hiện riêng vì nhật ký không xoá được.
 */
@Import(TestWebSecurityConfig.class)
class AuditLogApiIT extends IntegrationTestBase {

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PolicyReloader reloader;

    UUID company;
    UUID admin;
    UUID accountant;
    UUID director;
    UUID dispatcher;
    UUID driver;

    /** Người thực hiện giả của các dòng nhật ký trong một ca, để lọc ra đúng dữ liệu của ca đó. */
    UUID actor;

    UUID period;
    UUID role;

    @BeforeEach
    void prepare() {
        company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        admin = TestAccounts.create(jdbc, reloader, company, "ADMIN");
        accountant = TestAccounts.create(jdbc, reloader, company, "ACCOUNTANT");
        director = TestAccounts.create(jdbc, reloader, company, "DIRECTOR");
        dispatcher = TestAccounts.create(jdbc, reloader, company, "DISPATCHER");
        driver = TestAccounts.create(jdbc, reloader, company, "DRIVER");
        actor = UUID.randomUUID();
        period = UUID.randomUUID();
        role = UUID.randomUUID();
        insert(company, "2026-11-01T01:00:00Z", "PERIOD_CLOSED", "SettlementPeriod", period);
        insert(company, "2026-11-02T01:00:00Z", "AUTHZ_POLICY_CHANGED", "Role", role);
        insert(company, "2026-11-03T01:00:00Z", "ORDER_CANCELLED", "Order", UUID.randomUUID());
    }

    private void insert(UUID companyId, String at, String action, String entityType, UUID entityId) {
        jdbc.sql("""
                        insert into audit.audit_log (company_id, occurred_at, actor_user_id, actor_roles, action,
                                                     entity_type, entity_id, before, after, request_id)
                        values (:company, :at, :actor, array['ADMIN'], :action, :type, :entity,
                                '{"status": "OPEN"}', '{"status": "CLOSED"}', 'req-1')""")
                .param("company", companyId)
                .param("at", Timestamp.from(Instant.parse(at)))
                .param("actor", actor)
                .param("action", action)
                .param("type", entityType)
                .param("entity", entityId)
                .update();
    }

    private RequestSpecification as(UUID user) {
        return given().port(port)
                .header(TestWebSecurityConfig.TEST_USER_HEADER, user.toString())
                .header(TestWebSecurityConfig.TEST_COMPANY_HEADER, company.toString());
    }

    private ValidatableResponse search(UUID user, Map<String, ?> query) {
        return as(user).queryParam("actorUserId", actor.toString())
                .queryParams(query)
                .get("/api/v1/audit-log")
                .then();
    }

    @Test
    void adminSeesEveryEntityTypeNewestFirst() {
        search(admin, Map.of())
                .statusCode(200)
                .body("total", equalTo(3))
                .body("page", equalTo(0))
                .body("size", equalTo(50))
                .body("items.entityType", contains("Order", "Role", "SettlementPeriod"))
                .body("items[2].action", equalTo("PERIOD_CLOSED"))
                .body("items[2].before.status", equalTo("OPEN"))
                .body("items[2].after.status", equalTo("CLOSED"))
                .body("items[2].actorRoles", contains("ADMIN"))
                .body("items[2].requestId", equalTo("req-1"))
                .body("items[2]", not(hasKey("ip")));
    }

    @Test
    void settlementOnlySeesEverySettlementEntityTypeAndNothingElse() {
        // sáu loại của tab 7 (Đ-11); SettlementPeriod đã có từ prepare()
        for (var type :
                new String[] {"StatementLine", "StatementVersion", "PeriodReopenRequest", "Correction", "Paperwork"}) {
            insert(company, "2026-11-01T02:00:00Z", "PROBE", type, UUID.randomUUID());
        }
        search(accountant, Map.of())
                .statusCode(200)
                .body("total", equalTo(6))
                .body(
                        "items.entityType",
                        containsInAnyOrder(
                                "SettlementPeriod",
                                "StatementLine",
                                "StatementVersion",
                                "PeriodReopenRequest",
                                "Correction",
                                "Paperwork"));
    }

    @Test
    void directorSeesEverything() {
        search(director, Map.of()).statusCode(200).body("total", equalTo(3));
    }

    @Test
    void dispatcherIsForbidden() {
        search(dispatcher, Map.of()).statusCode(403).body("code", equalTo("FORBIDDEN"));
    }

    @Test
    void settlementOnlyCannotWidenByFilter() {
        search(accountant, Map.of("entityType", "Role"))
                .statusCode(200)
                .body("total", equalTo(0))
                .body("items", empty());
        search(accountant, Map.of("entityId", role.toString())).statusCode(200).body("total", equalTo(0));
    }

    @Test
    void driverIsForbidden() {
        search(driver, Map.of()).statusCode(403).body("code", equalTo("FORBIDDEN"));
    }

    @Test
    void anonymousIsUnauthenticated() {
        given().port(port).get("/api/v1/audit-log").then().statusCode(401).body("code", equalTo("UNAUTHENTICATED"));
    }

    @Test
    void filtersByEntityAndTimeRange() {
        search(admin, Map.of("entityType", "SettlementPeriod", "entityId", period.toString()))
                .statusCode(200)
                .body("total", equalTo(1));
        // from gồm cả, to không gồm
        search(admin, Map.of("from", "2026-11-02T01:00:00Z", "to", "2026-11-03T01:00:00Z"))
                .statusCode(200)
                .body("items.entityType", contains("Role"));
    }

    @Test
    void filtersByActionAcrossPages() {
        insert(company, "2026-11-04T01:00:00Z", "ORDER_CANCELLED", "Order", UUID.randomUUID());
        search(admin, Map.of("action", "ORDER_CANCELLED", "size", 1))
                .statusCode(200)
                .body("total", equalTo(2))
                .body("items.action", contains("ORDER_CANCELLED"));
        // bộ lọc chỉ thu hẹp, không mở rộng phạm vi phần đối soát
        search(accountant, Map.of("action", "ORDER_CANCELLED")).statusCode(200).body("total", equalTo(0));
    }

    @Test
    void filtersByActor() {
        as(admin)
                .queryParam("actorUserId", UUID.randomUUID().toString())
                .get("/api/v1/audit-log")
                .then()
                .statusCode(200)
                .body("total", equalTo(0));
    }

    @Test
    void paginatesWithTotalOldestFirst() {
        search(admin, Map.of("size", 2, "page", 1, "sort", "occurredAt,asc"))
                .statusCode(200)
                .body("total", equalTo(3))
                .body("items", hasSize(1))
                .body("items.entityType", containsInAnyOrder("Order"));
    }

    @Test
    void invalidPagingSortAndRangeAre422() {
        search(admin, Map.of("size", 201)).statusCode(422).body("code", equalTo("VALIDATION_FAILED"));
        search(admin, Map.of("page", -1)).statusCode(422);
        search(admin, Map.of("sort", "action,asc")).statusCode(422);
        search(admin, Map.of("from", "2026-11-02T00:00:00Z", "to", "2026-11-02T00:00:00Z"))
                .statusCode(422)
                .body("errors[0].code", equalTo("INVALID_RANGE"));
    }

    @Test
    void wrongTypesAreMalformedRequests() {
        search(admin, Map.of("entityId", "abc")).statusCode(400).body("code", equalTo("MALFORMED_REQUEST"));
        search(admin, Map.of("from", "2026-11-01")).statusCode(400).body("code", equalTo("MALFORMED_REQUEST"));
    }

    @Test
    void unusableValuesAre422NotServerErrors() {
        search(admin, Map.of("entityType", "\0")).statusCode(422);
        search(admin, Map.of("entityType", "A".repeat(65))).statusCode(422);
        search(admin, Map.of("from", "+300000-01-01T00:00:00Z"))
                .statusCode(422)
                .body("errors[0].code", equalTo("OUT_OF_RANGE"));
    }

    @Test
    void otherCompanyEntriesAreHidden() {
        insert(UUID.randomUUID(), "2026-11-04T01:00:00Z", "PERIOD_CLOSED", "SettlementPeriod", UUID.randomUUID());
        search(admin, Map.of()).statusCode(200).body("total", equalTo(3));
    }
}
