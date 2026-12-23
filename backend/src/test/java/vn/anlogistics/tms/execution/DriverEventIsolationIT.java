package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import io.restassured.response.Response;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.execution.application.DriverEventContext;
import vn.anlogistics.tms.execution.application.DriverEventHandler;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.HandlerDecision;

/** Lỗi của một sự kiện không làm hỏng cả lô (TC-010-I1 đến I3, ENG-010). */
@Import(DriverEventIsolationIT.TestHandlers.class)
class DriverEventIsolationIT extends TripScenario {

    private static final String FAILS = "TEST_FAILS";
    private static final String LOCKS = "TEST_LOCKS";
    private static final long LOCK_ID = 61_003;

    @Autowired
    PlatformTransactionManager transactionManager;

    @TestConfiguration
    static class TestHandlers {

        @Bean
        DriverEventHandler failingHandler() {
            return handler(FAILS, () -> {
                throw new IllegalStateException("test");
            });
        }

        /** Máy chủ thật không đặt lock_timeout, nên kiểm thử tự đặt trong giao dịch của sự kiện. */
        @Bean
        DriverEventHandler lockingHandler(JdbcClient jdbc) {
            return handler(LOCKS, () -> {
                jdbc.sql("set local lock_timeout = '200ms'").update();
                jdbc.sql("select pg_advisory_xact_lock(:id)::text")
                        .param("id", LOCK_ID)
                        .query(String.class)
                        .single();
            });
        }

        private static DriverEventHandler handler(String type, Runnable work) {
            return new DriverEventHandler() {
                @Override
                public Set<String> supportedTypes() {
                    return Set.of(type);
                }

                @Override
                public HandlerDecision handle(DriverEventContext ctx) {
                    work.run();
                    return HandlerDecision.transientApplied(List.of());
                }
            };
        }
    }

    @Test
    void permanentErrorRefusesOnlyTheThirdEvent() {
        var driver = driver();
        var events = fiveEvents(FAILS);

        send(driver, events)
                .then()
                .statusCode(200)
                .body("results.result", contains("APPLIED", "APPLIED", "REJECTED", "APPLIED", "APPLIED"))
                .body("results[2].reasonCode", equalTo("INTERNAL_ERROR"));

        assertThat(storedCount(events)).isEqualTo(4);
    }

    @Test
    void lockTimeoutAnswers503AndTheSameBatchAppliesOnceLater() {
        var driver = driver();
        var events = fiveEvents(LOCKS);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.sql("select pg_advisory_xact_lock(:id)::text")
                    .param("id", LOCK_ID)
                    .query(String.class)
                    .single();
            send(driver, events)
                    .then()
                    .statusCode(503)
                    .header("Retry-After", notNullValue())
                    .body("code", equalTo("SERVICE_UNAVAILABLE"));
        });
        assertThat(storedCount(events)).isEqualTo(2);

        send(driver, events)
                .then()
                .statusCode(200)
                .body("results.result", contains("DUPLICATE", "DUPLICATE", "APPLIED", "APPLIED", "APPLIED"));
        assertThat(storedCount(events)).isEqualTo(4);
    }

    @Test
    void invalidItemsAreRefusedAndTheOthersApplied() {
        var driver = driver();
        var events = fiveEvents("SHIFT_ENDED");
        events.get(1).put("unknownField", 1);
        events.get(3).remove("deviceTime");

        var results = send(driver, events).then().statusCode(200).extract();

        Map<String, String> reasons = new HashMap<>();
        results.<List<Map<String, Object>>>path("results")
                .forEach(r -> reasons.put(r.get("eventId").toString(), r.get("result") + ":" + r.get("reasonCode")));
        assertThat(reasons)
                .hasSize(5)
                .containsEntry(events.get(1).get("eventId").toString(), "REJECTED:MALFORMED_REQUEST")
                .containsEntry(events.get(3).get("eventId").toString(), "REJECTED:VALIDATION_FAILED");
        assertThat(storedCount(events)).isEqualTo(3);
    }

    @Test
    void itemWithoutIdRefusesTheRequest() {
        var events = fiveEvents("SHIFT_ENDED");
        events.get(2).remove("eventId");

        send(driver(), events).then().statusCode(400).body("code", equalTo("MALFORMED_REQUEST"));

        assertThat(storedCount(events)).isZero();
    }

    @Test
    void BR28_locationSamplesSentTwiceAreStoredOnce() {
        var driver = driver();
        UUID user = driver.session().userId();
        jdbc.sql("""
                        insert into execution.shifts (id, company_id, driver_user_id, started_at, last_activity_at)
                        values (:id, :company, :user, now(), now())""")
                .param("id", UUID.randomUUID())
                .param("company", company())
                .param("user", user)
                .update();
        as(driver.session())
                .body(Map.of("action", "GRANT", "policyVersion", "1.0"))
                .post("/api/v1/driver/consents")
                .then()
                .statusCode(200);
        await(() -> assertThat(activeConsents("execution", user) + activeConsents("tracking", user))
                .isEqualTo(2));
        var now = Instant.now();
        var event = event("LOCATION_SAMPLES", now);
        event.put(
                "payload",
                Map.of(
                        "points",
                        List.of(
                                Map.of("recordedAt", now.minusSeconds(60).toString(), "lat", 10.5, "lon", 106.5),
                                Map.of("recordedAt", now.toString(), "lat", 10.6, "lon", 106.6))));

        send(driver, List.of(event)).then().statusCode(200).body("results[0].result", equalTo("APPLIED"));
        await(() -> assertThat(points(user)).isEqualTo(2));
        send(driver, List.of(event)).then().statusCode(200).body("results[0].result", equalTo("APPLIED"));

        // sự kiện thứ hai được nghe xong rồi mới đếm lại
        await(() -> assertThat(jdbc.sql("""
                                select count(*) from shared.event_publication
                                where event_type like '%PhoneLocationsRecorded'
                                  and serialized_event like '%' || :id || '%' and completion_date is null""")
                        .param("id", event.get("eventId").toString())
                        .query(Integer.class)
                        .single())
                .isZero());
        assertThat(points(user)).isEqualTo(2);
    }

    private static void await(org.awaitility.core.ThrowingRunnable assertion) {
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(assertion);
    }

    private int activeConsents(String schema, UUID user) {
        return jdbc.sql("select count(*) from " + schema
                        + ".consent_lookup where user_id = :user and withdrawn_at is null")
                .param("user", user)
                .query(Integer.class)
                .single();
    }

    private int points(UUID user) {
        return jdbc.sql("select count(*) from tracking.location_points where driver_id = :user and source = 'PHONE'")
                .param("user", user)
                .query(Integer.class)
                .single();
    }

    private int storedCount(List<Map<String, Object>> events) {
        var ids = events.stream()
                .filter(e -> e.containsKey("eventId"))
                .map(e -> UUID.fromString(e.get("eventId").toString()))
                .toList();
        return jdbc.sql("select count(*) from execution.driver_events where id in (:ids)")
                .param("ids", ids)
                .query(Integer.class)
                .single();
    }

    private Response send(Driver driver, List<Map<String, Object>> events) {
        return as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID().toString(), "events", events))
                .post("/api/v1/driver/events:batch");
    }

    /** Năm sự kiện theo thứ tự giờ; sự kiện thứ ba có loại cần thử. */
    private static List<Map<String, Object>> fiveEvents(String thirdType) {
        var start = Instant.now().minusSeconds(10);
        var events = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < 5; i++) {
            events.add(event(i == 2 ? thirdType : "SHIFT_ENDED", start.plusSeconds(i)));
        }
        return events;
    }

    private static Map<String, Object> event(String type, Instant at) {
        var event = new HashMap<String, Object>();
        event.put("eventId", UUID.randomUUID().toString());
        event.put("type", type);
        event.put("deviceTime", at.toString());
        event.put("appVersion", "9.0.0");
        event.put("payload", Map.of());
        return event;
    }
}
