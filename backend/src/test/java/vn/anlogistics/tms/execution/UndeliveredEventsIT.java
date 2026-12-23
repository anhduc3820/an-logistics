package vn.anlogistics.tms.execution;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;

import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.awaitility.core.ThrowingRunnable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventReceived;
import vn.anlogistics.tms.shared.events.execution.UndeliveredEventResolved;

/** Bàn giao sự kiện không gửi được cho văn phòng (EP-004-T02, Đ-62). */
class UndeliveredEventsIT extends TripScenario {

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    WorkItemStore workItems;

    @Autowired
    FileStorage storage;

    @Test
    void TC102I1_sentTwiceIsOneRowAndOneWorkItem() {
        var driver = driver();
        var event = event("TASK_COMPLETED", Instant.now());

        handOver(driver, event).body("accepted", contains(id(event)));
        eventually(() -> assertThat(openItems(event, "DATA_ANOMALY", "NORMAL")).isEqualTo(1));
        handOver(driver, event).body("accepted", contains(id(event)));

        outboxIsDone(event);
        assertThat(resolutionOf(event)).isEqualTo("OPEN");
        assertThat(items(event)).isEqualTo(1);
    }

    /** EP-004-R02: nội dung mới chỉ thay dòng còn mở của chính người đã báo. */
    @Test
    void changedContentReplacesTheOpenRowOnlyForTheSameDriver() {
        var driver = driver();
        var event = new HashMap<>(event("TASK_COMPLETED", Instant.now()));
        event.put("payload", Map.of("photoKeys", List.of("old")));
        handOver(driver, event);
        handOver(driver, event);
        assertThat(contentOf(event)).isEqualTo("{\"photoKeys\": [\"old\"]} v0");

        event.put("payload", Map.of("photoKeys", List.of("new")));
        handOver(driver(), event).body("accepted", contains(id(event)));
        assertThat(contentOf(event)).isEqualTo("{\"photoKeys\": [\"old\"]} v0");
        handOver(driver, event).body("accepted", contains(id(event)));
        assertThat(contentOf(event)).isEqualTo("{\"photoKeys\": [\"new\"]} v1");
        outboxIsDone(event);
        assertThat(items(event)).isEqualTo(1);

        var dispatcher = login("DISPATCHER");
        resolve(dispatcher, event, Map.of("resolution", "DISMISSED", "note", "x", "version", 0))
                .statusCode(409);
        resolve(dispatcher, event, Map.of("resolution", "DISMISSED", "note", "x", "version", 1))
                .statusCode(204);
        event.put("payload", Map.of("photoKeys", List.of("late")));
        handOver(driver, event).body("accepted", contains(id(event)));
        assertThat(contentOf(event)).isEqualTo("{\"photoKeys\": [\"new\"]} v2");
    }

    @Test
    void TC102I2_eventAlreadyStoredCreatesNothing() {
        var driver = driver();
        var event = event("SHIFT_ENDED", Instant.now());
        batch(driver, event).body("results[0].result", equalTo("APPLIED"));

        handOver(driver, event).body("accepted", contains(id(event)));

        assertThat(rows(event)).isZero();
        assertThat(items(event)).isZero();
    }

    /** Ứng dụng cũ, mã lạ, trường lạ, U+0000 đều được nhận; toạ độ không vào cơ sở dữ liệu (BR-28). */
    @Test
    void TC102U2_oldAppAndBrokenItemsAreAcceptedOnTheRealDatabase() {
        var driver = driver();
        var broken = new HashMap<String, Object>();
        broken.put("eventId", "ev-" + UUID.randomUUID());
        broken.put("gps", Map.of("lat", 10.5));
        broken.put("location", Map.of("lat", 10.5, "lon", 106.5));
        broken.put("payload", Map.of("note", "a\u0000b", "location", Map.of("lat", 10.5)));

        given().port(port)
                .cookie("SESSION", driver.session().cookie())
                .cookie("XSRF-TOKEN", driver.session().xsrf())
                .header("X-XSRF-TOKEN", driver.session().xsrf())
                .header("X-App-Version", "0.0.1")
                .contentType(ContentType.JSON)
                .body(Map.of("deviceId", UUID.randomUUID(), "events", List.of(broken)))
                .post("/api/v1/driver/events/undeliverable")
                .then()
                .statusCode(200)
                .body("accepted", contains(broken.get("eventId")));

        assertThat(jdbc.sql("select payload::text from execution.undelivered_events where reported_by = :user")
                        .param("user", driver.session().userId())
                        .query(String.class)
                        .single())
                .isEqualTo("{\"note\": \"ab\"}");
    }

    @Test
    void TC102I4_acceptedAfterTheHandoverClosesTheItemWithoutAnAssignee() {
        var driver = driver();
        var event = event("SHIFT_ENDED", Instant.now());
        handOver(driver, event);
        eventually(() -> assertThat(openItems(event, "DATA_ANOMALY", "NORMAL")).isEqualTo(1));

        batch(driver, event).body("results[0].result", equalTo("APPLIED"));

        assertThat(resolutionOf(event)).isEqualTo("ENTERED");
        eventually(() -> assertThat(jdbc.sql("""
                                select count(*) from dispatch.work_items
                                where source_ref_type = 'UndeliveredEvent' and source_ref_id = :id
                                  and status = 'CLOSED' and assignee_user_id is null""")
                        .param("id", uuid(event))
                        .query(Integer.class)
                        .single())
                .isEqualTo(1));
    }

    @Test
    void TC102I5_SOS_refusedSosAlertsAndEscalatesOnce() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        var event = event("SOS_RAISED", Instant.parse("2026-12-22T18:05:00Z"));

        handOver(driver, event);
        handOver(driver, event);

        eventually(() -> assertThat(openItems(event, "SOS", "CRITICAL")).isEqualTo(1));
        eventually(() -> assertThat(notifications(dispatcher.userId(), "SOS", uuid(event)))
                .isEqualTo(1));
        UUID item = jdbc.sql("select id from dispatch.work_items where source_ref_id = :id and title like '%01:05'")
                .param("id", uuid(event))
                .query(UUID.class)
                .single();
        // SosEscalationJob đọc đúng hai lệnh này; chưa ai nhận thì leo thang một lần (Đ-19)
        assertThat(workItems.findWaitingSos()).extracting(sos -> sos.id()).contains(item);
        assertThat(workItems.markEscalated(company(), item, Instant.now())).isTrue();
        assertThat(workItems.markEscalated(company(), item, Instant.now())).isFalse();
        assertThat(items(event)).isEqualTo(1);
        assertThat(notifications(dispatcher.userId(), "SOS", uuid(event))).isEqualTo(1);
    }

    @Test
    void TC102I6_BR28_locationSamplesAreConfirmedButNotKept() {
        var driver = driver();
        var event = event("LOCATION_SAMPLES", Instant.now());

        handOver(driver, event).body("accepted", contains(id(event)));

        assertThat(rows(event)).isZero();
        assertThat(items(event)).isZero();
    }

    @Test
    void TC102I7_resolvedBeforeReceivedLeavesNoOpenItem() {
        var event = event("STOP_ARRIVED", Instant.now());

        publish(resolved(event));
        outboxIsDone(event);
        publish(received(event));
        outboxIsDone(event);

        assertThat(items(event)).isZero();
    }

    @Test
    void TC102I7_resolvedClosesTheItemEvenWhenTheMarkerIsGoneAndNobodyElseCan() {
        var dispatcher = login("DISPATCHER");
        var event = event("STOP_ARRIVED", Instant.now());
        publish(received(event));
        eventually(() -> assertThat(openItems(event, "DATA_ANOMALY", "NORMAL")).isEqualTo(1));
        UUID item = jdbc.sql("select id from dispatch.work_items where source_ref_id = :id")
                .param("id", uuid(event))
                .query(UUID.class)
                .single();
        as(dispatcher)
                .body(Map.of("resolutionNote", "xong", "version", 0))
                .post("/api/v1/work-items/" + item + "/close")
                .then()
                .statusCode(409)
                .body("code", equalTo("INVALID_STATE_TRANSITION"));

        jdbc.sql("delete from shared.processed_events where event_id = :id")
                .param("id", uuid(event))
                .update();
        publish(resolved(event));

        eventually(() -> assertThat(openItems(event, "DATA_ANOMALY", "NORMAL")).isZero());
        assertThat(items(event)).isEqualTo(1);
    }

    @Test
    void TC104I1_dismissOnceWithANoteAndOnlyInsideTheCompany() {
        var dispatcher = login("DISPATCHER");
        var event = event("SHIFT_ENDED", Instant.now());
        handOver(driver(), event);
        eventually(() -> assertThat(openItems(event, "DATA_ANOMALY", "NORMAL")).isEqualTo(1));

        as(dispatcher)
                .get("/api/v1/undelivered-events/" + id(event))
                .then()
                .statusCode(200)
                .body("type", equalTo("SHIFT_ENDED"))
                .body("reasonCode", equalTo("INTERNAL_ERROR"))
                .body("canEnter", equalTo(false));
        resolve(dispatcher, event, Map.of("resolution", "DISMISSED", "version", 0))
                .statusCode(422);
        resolve(dispatcher, event, Map.of("resolution", "ENTERED", "version", 0))
                .statusCode(409)
                .body("code", equalTo("INVALID_STATE_TRANSITION"));
        resolve(dispatcher, event, Map.of("resolution", "DISMISSED", "note", "Đã kết thúc ca", "version", 0))
                .statusCode(204);
        resolve(dispatcher, event, Map.of("resolution", "DISMISSED", "note", "Đã kết thúc ca", "version", 0))
                .statusCode(409)
                .body("code", equalTo("VERSION_CONFLICT"));

        assertThat(resolutionOf(event)).isEqualTo("DISMISSED");
        eventually(() -> assertThat(openItems(event, "DATA_ANOMALY", "NORMAL")).isZero());

        var foreign = event("SHIFT_ENDED", Instant.now());
        handOver(driver(), foreign);
        jdbc.sql("update execution.undelivered_events set company_id = :other where id = :id")
                .param("other", UUID.randomUUID())
                .param("id", uuid(foreign))
                .update();
        as(dispatcher).get("/api/v1/undelivered-events/" + id(foreign)).then().statusCode(404);
        resolve(dispatcher, foreign, Map.of("resolution", "DISMISSED", "note", "x", "version", 0))
                .statusCode(404);
    }

    @Test
    void TC104I2_BR15_laterEntryWithTheOriginalIdClosesTheItemAndTheDriversCopyIsADuplicate() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver, vehicle());
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/dispatch")
                .then()
                .statusCode(200);
        String stop = as(dispatcher)
                .get("/api/v1/trips/" + trip)
                .then()
                .statusCode(200)
                .extract()
                .path("stops[0].id");
        Instant pressedAt = Instant.now().minusSeconds(1);
        var event = new HashMap<>(event("STOP_ARRIVED", pressedAt));
        event.put("tripId", trip);
        event.put("stopId", stop);
        handOver(driver, event);
        eventually(() -> assertThat(openItems(event, "DATA_ANOMALY", "NORMAL")).isEqualTo(1));
        as(dispatcher)
                .get("/api/v1/undelivered-events/" + id(event))
                .then()
                .statusCode(200)
                .body("canEnter", equalTo(true));
        String item = as(dispatcher)
                .get("/api/v1/work-items?size=200")
                .then()
                .body("items.sourceRefType", hasItem("UndeliveredEvent"))
                .extract()
                .path("items.find { it.sourceRefId == '" + id(event) + "' }.id");
        as(dispatcher)
                .body(Map.of("resolutionNote", "xong", "version", 0))
                .post("/api/v1/work-items/" + item + "/close")
                .then()
                .statusCode(409);

        String photo = "proofs/" + company() + "/2026/12/" + UUID.randomUUID() + ".jpg";
        storage.putObject(
                FileStorage.Bucket.PROOFS,
                photo,
                new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4},
                "image/jpeg");
        var started = new HashMap<>(event("TRIP_STARTED", pressedAt.minusMillis(10)));
        started.put("payload", Map.of("odometerKm", 12000));
        as(dispatcher)
                .body(Map.of(
                        "reasonCode",
                        "NO_PHONE",
                        "note",
                        "Điện thoại hỏng",
                        "documentPhotoKeys",
                        List.of(photo),
                        "events",
                        List.of(laterEntry(started), laterEntry(event))))
                .post("/api/v1/trips/" + trip + "/backfill-events")
                .then()
                .statusCode(200)
                .body("results.result", everyItem(startsWith("APPLIED")));

        assertThat(resolutionOf(event)).isEqualTo("ENTERED");
        eventually(() -> assertThat(openItems(event, "DATA_ANOMALY", "NORMAL")).isZero());
        batch(driver, event).body("results[0].result", equalTo("DUPLICATE"));
        assertThat(count("select count(*) from execution.driver_events where id = :id", event))
                .isEqualTo(1);
    }

    @Test
    void applicationMayNotDeleteHandedOverEvents() {
        for (String privilege : List.of("DELETE", "TRUNCATE")) {
            assertThat(jdbc.sql("select has_table_privilege('tms_app', 'execution.undelivered_events', :p)")
                            .param("p", privilege)
                            .query(Boolean.class)
                            .single())
                    .as(privilege)
                    .isFalse();
        }
    }

    private UndeliveredEventReceived received(Map<String, Object> event) {
        return new UndeliveredEventReceived(
                UUID.randomUUID(), Instant.now(), company(), uuid(event), null, null, "STOP_ARRIVED", null);
    }

    private UndeliveredEventResolved resolved(Map<String, Object> event) {
        return new UndeliveredEventResolved(
                UUID.randomUUID(), Instant.now(), company(), uuid(event), "ENTERED", null, null);
    }

    private void publish(Object event) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> events.publishEvent(event));
    }

    /** Mọi nơi nhận các tin về sự kiện này đã chạy xong. */
    private void outboxIsDone(Map<String, Object> event) {
        eventually(() -> assertThat(jdbc.sql("""
                                select count(*) from shared.event_publication
                                where event_type like '%UndeliveredEvent%'
                                  and serialized_event like '%' || :id || '%' and completion_date is null""")
                        .param("id", id(event))
                        .query(Integer.class)
                        .single())
                .isZero());
    }

    private int notifications(UUID user, String type, UUID ref) {
        return jdbc.sql("""
                        select count(*) from notification.notifications
                        where user_id = :user and type = :type and ref_id = :ref""")
                .param("user", user)
                .param("type", type)
                .param("ref", ref)
                .query(Integer.class)
                .single();
    }

    private int openItems(Map<String, Object> event, String type, String severity) {
        return jdbc.sql("""
                        select count(*) from dispatch.work_items
                        where source_ref_type = 'UndeliveredEvent' and source_ref_id = :id and status <> 'CLOSED'
                          and type = :type and severity = :severity""")
                .param("id", uuid(event))
                .param("type", type)
                .param("severity", severity)
                .query(Integer.class)
                .single();
    }

    private int items(Map<String, Object> event) {
        return count("select count(*) from dispatch.work_items where source_ref_id = :id", event);
    }

    private int rows(Map<String, Object> event) {
        return count("select count(*) from execution.undelivered_events where id = :id", event);
    }

    private int count(String sql, Map<String, Object> event) {
        return jdbc.sql(sql).param("id", uuid(event)).query(Integer.class).single();
    }

    private String contentOf(Map<String, Object> event) {
        return jdbc.sql("select payload::text || ' v' || version from execution.undelivered_events where id = :id")
                .param("id", uuid(event))
                .query(String.class)
                .single();
    }

    private String resolutionOf(Map<String, Object> event) {
        return jdbc.sql("select resolution from execution.undelivered_events where id = :id")
                .param("id", uuid(event))
                .query(String.class)
                .single();
    }

    private ValidatableResponse handOver(Driver driver, Map<String, Object> event) {
        var item = new HashMap<>(event);
        item.put("reasonCode", "INTERNAL_ERROR");
        return as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID(), "events", List.of(item)))
                .post("/api/v1/driver/events/undeliverable")
                .then()
                .statusCode(200);
    }

    /** Như màn hình văn phòng: nhập bù không nhận {@code appVersion} và {@code tripId} của điện thoại (EP-004-R10). */
    private static Map<String, Object> laterEntry(Map<String, Object> event) {
        var entry = new HashMap<>(event);
        entry.keySet().retainAll(List.of("eventId", "type", "stopId", "deviceTime", "payload"));
        return entry;
    }

    private ValidatableResponse resolve(Session session, Map<String, Object> event, Map<String, Object> body) {
        return as(session)
                .body(body)
                .post("/api/v1/undelivered-events/" + id(event) + "/resolve")
                .then();
    }

    private ValidatableResponse batch(Driver driver, Map<String, Object> event) {
        return as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID(), "events", List.of(event)))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200);
    }

    private static void eventually(ThrowingRunnable assertion) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(assertion);
    }

    private static String id(Map<String, Object> event) {
        return (String) event.get("eventId");
    }

    private static UUID uuid(Map<String, Object> event) {
        return UUID.fromString(id(event));
    }

    private static Map<String, Object> event(String type, Instant at) {
        return Map.of(
                "eventId",
                UUID.randomUUID().toString(),
                "type",
                type,
                "deviceTime",
                at.toString(),
                "appVersion",
                "9.0.0",
                "payload",
                Map.of());
    }
}
