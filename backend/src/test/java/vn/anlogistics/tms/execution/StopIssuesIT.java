package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.FileStorage;

/**
 * Kiểm thử tích hợp ngoại lệ tại điểm và giao thất bại (P13-T01; DRV-06, BR-06, BR-13): sự kiện đi qua
 * {@code events:batch}, ghi {@code execution.stop_issues}, tạo việc cần xử lý {@code STOP_ISSUE} và cập nhật đơn.
 */
class StopIssuesIT extends TripScenario {

    @Autowired
    private WorkItemStore workItems;

    @Autowired
    private JdbcClient jdbc;

    private static final byte[] JPEG_BYTES =
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4};

    @Autowired
    FileStorage storage;

    @Test
    void BR13_recordsShortageAndBR06_recordsFailedDelivery() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        UUID vehicleId = vehicle();
        String orderId = order(dispatcher, customer());
        String tripId = createTrip(dispatcher, orderId);
        assign(dispatcher, tripId, driver, vehicleId);
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/dispatch")
                .then()
                .statusCode(200);

        var view = as(driver.session())
                .get("/api/v1/driver/trips/" + tripId)
                .then()
                .statusCode(200)
                .extract();
        String pickupStopId = view.path("stops[0].id");
        String pickupTaskId = view.path("stops[0].tasks[0].id");
        String deliveryStopId = view.path("stops[1].id");
        String deliveryTaskId = view.path("stops[1].tasks[0].id");

        UUID deviceId = UUID.randomUUID();
        Instant t0 = Instant.now();
        var events = new ArrayList<Map<String, Object>>();
        events.add(event("TRIP_ACCEPTED", tripId, null, null, t0, Map.of()));
        events.add(event(
                "TRIP_STARTED",
                tripId,
                null,
                null,
                t0.plusSeconds(5),
                Map.of("odometerKm", 1000, "odometerPhotoKey", putJpeg())));
        events.add(event("STOP_ARRIVED", tripId, pickupStopId, null, t0.plusSeconds(10), Map.of()));
        events.add(event(
                "STOP_WORK_STARTED", tripId, pickupStopId, null, t0.plusSeconds(15), Map.of("handledBy", "WAREHOUSE")));
        events.add(event(
                "TASK_ISSUE_REPORTED",
                tripId,
                pickupStopId,
                pickupTaskId,
                t0.plusSeconds(20),
                Map.of(
                        "issueType",
                        "SHORT",
                        "reasonCode",
                        "COUNT_MISMATCH",
                        "note",
                        "Thiếu hai kiện",
                        "photoKeys",
                        List.of(putJpeg()),
                        "items",
                        List.of(Map.of("expectedQty", 10, "actualQty", 8)))));
        // Đ-41: việc đã DONE_WITH_ISSUES, xe chưa rời điểm vẫn nhận thêm ngoại lệ
        events.add(event(
                "TASK_ISSUE_REPORTED",
                tripId,
                pickupStopId,
                pickupTaskId,
                t0.plusSeconds(22),
                Map.of("issueType", "WRONG_GOODS", "reasonCode", "OTHER", "note", "Sai mã hàng")));
        events.add(event("STOP_DEPARTED", tripId, pickupStopId, null, t0.plusSeconds(25), Map.of()));
        events.add(event("STOP_ARRIVED", tripId, deliveryStopId, null, t0.plusSeconds(30), Map.of()));
        events.add(event(
                "TASK_FAILED",
                tripId,
                deliveryStopId,
                deliveryTaskId,
                t0.plusSeconds(35),
                Map.of(
                        "reasonCode",
                        "WRONG_ADDRESS",
                        "failureParty",
                        "CUSTOMER",
                        "note",
                        "Sai địa chỉ",
                        "photoKeys",
                        List.of(putJpeg()))));

        var response = as(driver.session())
                .body(Map.of("deviceId", deviceId, "events", events))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .extract();
        List<String> results = response.path("results.result");
        // hai STOP_ARRIVED không gửi toạ độ nên bị gắn cờ lệch vùng địa lý (BR-10)
        assertThat(results)
                .containsExactly(
                        "APPLIED",
                        "APPLIED",
                        "APPLIED_WITH_FLAGS",
                        "APPLIED",
                        "APPLIED",
                        "APPLIED",
                        "APPLIED",
                        "APPLIED_WITH_FLAGS",
                        "APPLIED");

        // sau khi rời điểm thì là xung đột đồng bộ (BR-16)
        as(driver.session())
                .body(Map.of(
                        "deviceId",
                        deviceId,
                        "events",
                        List.of(event(
                                "TASK_ISSUE_REPORTED",
                                tripId,
                                pickupStopId,
                                pickupTaskId,
                                t0.plusSeconds(60),
                                Map.of("issueType", "OVER", "reasonCode", "OTHER", "note", "Thừa")))))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("CONFLICT"));

        as(driver.session())
                .get("/api/v1/driver/trips/" + tripId)
                .then()
                .statusCode(200)
                .body("stops[0].status", equalTo("DONE_WITH_ISSUES"))
                .body("stops[1].status", equalTo("FAILED"));

        assertThat(count("select count(*) from execution.stop_issues where trip_id = cast(:id as uuid)", tripId))
                .isEqualTo(2);
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(count(
                                "select count(*) from dispatch.work_items where trip_id = cast(:id as uuid)"
                                        + " and type = 'STOP_ISSUE'",
                                tripId))
                        .isEqualTo(3));
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> as(dispatcher)
                        .get("/api/v1/orders/" + orderId)
                        .then()
                        .statusCode(200)
                        .body("order.status", equalTo("FAILED")));
        assertThat(count(
                        "select count(*) from ordering.order_points where order_id = cast(:id as uuid)"
                                + " and failure_party = 'CUSTOMER'",
                        orderId))
                .isEqualTo(1);
    }

    @Test
    void SOS_createsCriticalWorkItemForRunningTrip() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        UUID vehicleId = vehicle();
        String tripId = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, tripId, driver, vehicleId);
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/dispatch")
                .then()
                .statusCode(200);

        Instant t0 = Instant.now();
        var events = List.of(
                event("TRIP_ACCEPTED", tripId, null, null, t0, Map.of()),
                event(
                        "TRIP_STARTED",
                        tripId,
                        null,
                        null,
                        t0.plusSeconds(5),
                        Map.of("odometerKm", 1000, "odometerPhotoKey", putJpeg())),
                event("SOS_RAISED", tripId, null, null, t0.plusSeconds(10), Map.of()));
        as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID(), "events", events))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[2].result", equalTo("APPLIED"));

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(count(
                                "select count(*) from dispatch.work_items where trip_id = cast(:id as uuid)"
                                        + " and type = 'SOS' and severity = 'CRITICAL'",
                                tripId))
                        .isEqualTo(1));

        // SOS_noEscalationWhenAssigned (Đ-19): đã có người nhận thì job leo thang không thấy nữa
        jdbc.sql("update dispatch.work_items set assignee_user_id = :user where trip_id = cast(:id as uuid)")
                .param("user", UUID.randomUUID())
                .param("id", tripId)
                .update();
        assertThat(workItems.findWaitingSos())
                .noneMatch(sos -> count(
                                "select count(*) from dispatch.work_items where trip_id = cast(:id as uuid)"
                                        + " and id = '" + sos.id() + "'",
                                tripId)
                        == 1);
    }

    /** TC-013-I1 (Đ-60 DEC-03): ngoài ca vẫn báo động, nhưng không lưu vị trí dù điện thoại gửi và đồng ý còn hiệu lực. */
    @Test
    void BR28_sosOutsideShiftOpensWorkItemWithoutLocation() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        as(driver.session())
                .body(Map.of("action", "GRANT", "policyVersion", "1.0"))
                .post("/api/v1/driver/consents")
                .then()
                .statusCode(200);
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> as(driver.session())
                        .get("/api/v1/driver/bootstrap")
                        .then()
                        .statusCode(200)
                        .body("consent.active", equalTo(true)));

        var sos = event("SOS_RAISED", null, null, null, Instant.now(), Map.of());
        sos.put("location", Map.of("lat", 10.9, "lon", 106.7, "accuracyM", 5));
        as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID(), "events", List.of(sos)))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .body("results[0].result", equalTo("APPLIED_WITH_FLAGS"))
                .body("results[0].flags", hasItem("outside_shift"));

        String eventId = sos.get("eventId").toString();
        assertThat(count(
                        "select count(*) from execution.incidents where event_id = cast(:id as uuid) and is_sos"
                                + " and geo is null",
                        eventId))
                .isEqualTo(1);
        assertThat(count("select count(*) from execution.event_locations where event_id = cast(:id as uuid)", eventId))
                .isZero();
        String incidentId = jdbc.sql("select id::text from execution.incidents where event_id = cast(:id as uuid)")
                .param("id", eventId)
                .query(String.class)
                .single();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(count(
                            "select count(*) from dispatch.work_items where source_ref_id = cast(:id as uuid)"
                                    + " and type = 'SOS' and severity = 'CRITICAL' and title like '%không có ca đang mở%'",
                            incidentId))
                    .isEqualTo(1);
            assertThat(jdbc.sql("select count(*) from notification.notifications where user_id = :user"
                                    + " and ref_id = cast(:id as uuid)")
                            .param("user", dispatcher.userId())
                            .param("id", incidentId)
                            .query(Integer.class)
                            .single())
                    .isEqualTo(1);
        });
    }

    /** TC-114-I1: cùng một SOS tới hai lần cùng lúc chỉ mở một việc và báo một lần (ENG-114). */
    @Test
    void SOS_twoSimultaneousCopiesRaiseOneAlarm() throws Exception {
        login("DISPATCHER");
        for (int round = 0; round < 5; round++) {
            var driver = driver();
            var body = Map.of(
                    "deviceId",
                    UUID.randomUUID(),
                    "events",
                    List.of(event("SOS_RAISED", null, null, null, Instant.now(), Map.of())));
            var gate = new CountDownLatch(1);
            Callable<String> send = () -> {
                gate.await();
                return as(driver.session())
                        .body(body)
                        .post("/api/v1/driver/events:batch")
                        .then()
                        .statusCode(200)
                        .extract()
                        .path("results[0].result");
            };
            try (var pool = Executors.newFixedThreadPool(2)) {
                var first = pool.submit(send);
                var second = pool.submit(send);
                gate.countDown();
                assertThat(List.of(first.get(), second.get()))
                        .containsExactlyInAnyOrder("APPLIED_WITH_FLAGS", "DUPLICATE");
            }
            String userId = driver.session().userId().toString();
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() ->
                            assertThat(count(WORK_ITEMS_OF_DRIVER, userId)).isEqualTo(1));
            // mọi SosRaised của tài xế này, đã xử lý hay chưa, đều nằm trong bảng outbox
            assertThat(count(
                            "select count(distinct serialized_event::json ->> 'eventId') from shared.event_publication"
                                    + " where event_type like '%SosRaised' and serialized_event like '%' || :id || '%'",
                            userId))
                    .isLessThanOrEqualTo(1);
            assertThat(count(WORK_ITEMS_OF_DRIVER, userId)).isEqualTo(1);
        }
    }

    private static final String WORK_ITEMS_OF_DRIVER =
            "select count(*) from dispatch.work_items where driver_user_id = cast(:id as uuid) and type = 'SOS'";

    /** TC-007-I1 (Đ-66): không có chuyến vẫn biết gọi ai; nhật ký và thông báo không có tên, số điện thoại. */
    @Test
    void SOS_withoutTripNamesTheDriverOnlyInTheList() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        var sos = event("SOS_RAISED", null, null, null, Instant.now(), Map.of());
        as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID(), "events", List.of(sos)))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200);
        String driverId = driver.session().userId().toString();
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(count(
                                "select count(*) from dispatch.work_items where driver_user_id = cast(:id as uuid)",
                                driverId))
                        .isEqualTo(1));
        String item = jdbc.sql("select id::text from dispatch.work_items where driver_user_id = :user")
                .param("user", driver.session().userId())
                .query(String.class)
                .single();
        var profile = jdbc.sql("select full_name, phone from identity.users where id = :user")
                .param("user", driver.session().userId())
                .query()
                .singleRow();
        String name = profile.get("full_name").toString();
        String phone = profile.get("phone").toString();

        as(dispatcher)
                .get("/api/v1/work-items?size=200")
                .then()
                .statusCode(200)
                .body("items.find { it.id == '" + item + "' }.driverName", equalTo(name))
                .body("items.find { it.id == '" + item + "' }.driverPhone", equalTo(phone));

        as(dispatcher)
                .body(Map.of("version", 0))
                .post("/api/v1/work-items/" + item + "/assign")
                .then()
                .statusCode(200);
        as(dispatcher)
                .body(Map.of("resolutionNote", "Đã gọi", "version", 1))
                .post("/api/v1/work-items/" + item + "/close")
                .then()
                .statusCode(200);
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(
                                count("select count(*) from audit.audit_log where entity_id = cast(:id as uuid)", item))
                        .isEqualTo(3));
        assertThat(jdbc.sql("""
                                select (select count(*) from audit.audit_log a where a.entity_id = cast(:item as uuid)
                                          and position(:text in a::text) > 0)
                                     + (select count(*) from dispatch.work_items w where w.id = cast(:item as uuid)
                                          and position(:text in w::text) > 0)
                                     + (select count(*) from notification.notifications n
                                         where position(:text in n.title) > 0)""")
                        .param("item", item)
                        .param("text", phone)
                        .query(Integer.class)
                        .single())
                .isZero();
        assertThat(count(
                        "select count(*) from audit.audit_log where entity_id = cast(:id as uuid)"
                                + " and (before ->> 'driverName' is not null or after ->> 'driverName' is not null)",
                        item))
                .isZero();
    }

    @Test
    void BR14_completesTripWithEndOdometer() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        UUID vehicleId = vehicle();
        String orderId = order(dispatcher, customer());
        String tripId = createTrip(dispatcher, orderId);
        assign(dispatcher, tripId, driver, vehicleId);
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/dispatch")
                .then()
                .statusCode(200);
        var view = as(driver.session())
                .get("/api/v1/driver/trips/" + tripId)
                .then()
                .statusCode(200)
                .extract();
        String pickupStopId = view.path("stops[0].id");
        String deliveryStopId = view.path("stops[1].id");

        Instant t0 = Instant.now();
        var events = List.of(
                event("TRIP_ACCEPTED", tripId, null, null, t0, Map.of()),
                event(
                        "TRIP_STARTED",
                        tripId,
                        null,
                        null,
                        t0.plusSeconds(5),
                        Map.of("odometerKm", 1000, "odometerPhotoKey", putJpeg())),
                event(
                        "STOP_SKIPPED",
                        tripId,
                        pickupStopId,
                        null,
                        t0.plusSeconds(10),
                        Map.of("reasonCode", "OTHER", "note", "Bỏ")),
                event(
                        "STOP_SKIPPED",
                        tripId,
                        deliveryStopId,
                        null,
                        t0.plusSeconds(15),
                        Map.of("reasonCode", "OTHER", "note", "Bỏ")),
                event(
                        "TRIP_COMPLETED",
                        tripId,
                        null,
                        null,
                        t0.plusSeconds(20),
                        Map.of("odometerKm", 1120, "odometerPhotoKey", putJpeg())));
        List<String> results = as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID(), "events", events))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200)
                .extract()
                .path("results.result");

        assertThat(results).containsOnly("APPLIED");
        assertThat(count(
                        "select count(*) from dispatch.trips where id = cast(:id as uuid) and status = 'COMPLETED'"
                                + " and odometer_end_km = 1120",
                        tripId))
                .isEqualTo(1);
        // chưa có thiết bị GSHT: km có hàng/rỗng để trống kèm cờ
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(count(
                                "select count(*) from execution.billable_facts where trip_id = cast(:id as uuid)"
                                        + " and fact_type in ('LOADED_KM','EMPTY_KM') and value_numeric is null"
                                        + " and 'distance_unavailable' = any(flags)",
                                tripId))
                        .isEqualTo(2));
    }

    /** Đ-60 (DEC-02): điểm giao bị bỏ qua, chuyến kết thúc; đơn đã lên hàng vẫn xếp lại được. */
    @Test
    void DR01_skippedDeliveryGoesBackToPlanningWhenTheTripCompletes() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        UUID vehicleId = vehicle();
        String orderId = order(dispatcher, customer());
        String tripId = createTrip(dispatcher, orderId);
        assign(dispatcher, tripId, driver, vehicleId);
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/dispatch")
                .then()
                .statusCode(200);
        var view = as(driver.session())
                .get("/api/v1/driver/trips/" + tripId)
                .then()
                .statusCode(200)
                .extract();
        String pickupStopId = view.path("stops[0].id");
        String pickupTaskId = view.path("stops[0].tasks[0].id");
        String deliveryStopId = view.path("stops[1].id");

        Instant t0 = Instant.now();
        var events = List.of(
                event("TRIP_ACCEPTED", tripId, null, null, t0, Map.of()),
                event(
                        "TRIP_STARTED",
                        tripId,
                        null,
                        null,
                        t0.plusSeconds(5),
                        Map.of("odometerKm", 1000, "odometerPhotoKey", putJpeg())),
                event("STOP_ARRIVED", tripId, pickupStopId, null, t0.plusSeconds(10), Map.of()),
                event(
                        "STOP_WORK_STARTED",
                        tripId,
                        pickupStopId,
                        null,
                        t0.plusSeconds(15),
                        Map.of("handledBy", "WAREHOUSE")),
                event(
                        "TASK_ISSUE_REPORTED",
                        tripId,
                        pickupStopId,
                        pickupTaskId,
                        t0.plusSeconds(20),
                        Map.of(
                                "issueType",
                                "SHORT",
                                "reasonCode",
                                "COUNT_MISMATCH",
                                "note",
                                "Thiếu hai kiện",
                                "photoKeys",
                                List.of(putJpeg()))),
                event("STOP_DEPARTED", tripId, pickupStopId, null, t0.plusSeconds(25), Map.of()),
                event(
                        "STOP_SKIPPED",
                        tripId,
                        deliveryStopId,
                        null,
                        t0.plusSeconds(30),
                        Map.of("reasonCode", "GATE_CLOSED")),
                event(
                        "TRIP_COMPLETED",
                        tripId,
                        null,
                        null,
                        t0.plusSeconds(35),
                        Map.of("odometerKm", 1120, "odometerPhotoKey", putJpeg())));
        var batch = Map.of("deviceId", UUID.randomUUID(), "events", events);
        // gửi hai lần: lần sau không được tạo thêm việc cần xử lý
        for (int i = 0; i < 2; i++) {
            as(driver.session())
                    .body(batch)
                    .post("/api/v1/driver/events:batch")
                    .then()
                    .statusCode(200);
        }

        assertThat(count(
                        "select count(*) from dispatch.trips where id = cast(:id as uuid) and status = 'COMPLETED'",
                        tripId))
                .isEqualTo(1);
        assertThat(count(
                        "select count(*) from dispatch.stop_tasks t join dispatch.stops s on s.id = t.stop_id"
                                + " where s.trip_id = cast(:id as uuid) and t.status = 'PENDING'",
                        tripId))
                .isZero();
        assertThat(count(
                        "select count(*) from dispatch.stops where id = cast(:id as uuid) and status = 'SKIPPED'",
                        deliveryStopId))
                .isEqualTo(1);
        String items = "select count(*) from dispatch.work_items where order_id = cast(:id as uuid)"
                + " and type = 'STOP_ISSUE' and title like 'Điểm bị bỏ qua%hàng còn trên xe%'";
        assertThat(count(items, orderId)).isEqualTo(1);

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> as(dispatcher)
                        .get("/api/v1/dispatch-board")
                        .then()
                        .statusCode(200)
                        .body("waitingOrders.id", hasItem(orderId)));
        String second = createTrip(dispatcher, orderId);
        as(dispatcher)
                .get("/api/v1/trips/" + second)
                .then()
                .statusCode(200)
                .body("stops.size()", equalTo(1))
                .body("stops[0].addressText", equalTo("Đại lý A"));
        assertThat(count(items, orderId)).isEqualTo(1);
    }

    @Test
    void BR06_attachReturnCreatesDonePickupAtSameStop() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        UUID vehicleId = vehicle();
        String orderId = order(dispatcher, customer());
        String tripId = createTrip(dispatcher, orderId);
        assign(dispatcher, tripId, driver, vehicleId);
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/dispatch")
                .then()
                .statusCode(200);
        var view = as(driver.session())
                .get("/api/v1/driver/trips/" + tripId)
                .then()
                .statusCode(200)
                .extract();
        String pickupStopId = view.path("stops[0].id");
        String deliveryStopId = view.path("stops[1].id");
        String deliveryTaskId = view.path("stops[1].tasks[0].id");

        Instant t0 = Instant.now();
        var events = List.of(
                event("TRIP_ACCEPTED", tripId, null, null, t0, Map.of()),
                event(
                        "TRIP_STARTED",
                        tripId,
                        null,
                        null,
                        t0.plusSeconds(5),
                        Map.of("odometerKm", 1000, "odometerPhotoKey", putJpeg())),
                event("STOP_ARRIVED", tripId, pickupStopId, null, t0.plusSeconds(10), Map.of()),
                event("STOP_ARRIVED", tripId, deliveryStopId, null, t0.plusSeconds(30), Map.of()),
                event(
                        "TASK_FAILED",
                        tripId,
                        deliveryStopId,
                        deliveryTaskId,
                        t0.plusSeconds(35),
                        Map.of(
                                "reasonCode",
                                "WRONG_ADDRESS",
                                "failureParty",
                                "CUSTOMER",
                                "note",
                                "Sai địa chỉ",
                                "photoKeys",
                                List.of(putJpeg()))));
        as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID(), "events", events))
                .post("/api/v1/driver/events:batch")
                .then()
                .statusCode(200);

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(count(
                                "select count(*) from dispatch.work_items where trip_id = cast(:id as uuid)"
                                        + " and type = 'STOP_ISSUE'",
                                tripId))
                        .isEqualTo(1));
        String workItemId = jdbc.sql("select id::text from dispatch.work_items where trip_id = cast(:id as uuid)"
                        + " and type = 'STOP_ISSUE'")
                .param("id", tripId)
                .query(String.class)
                .single();

        as(dispatcher)
                .body(Map.of("mode", "ATTACH_TO_TRIP", "version", 0))
                .post("/api/v1/work-items/" + workItemId + "/resolve-return")
                .then()
                .statusCode(200)
                .body("status", equalTo("CLOSED"));

        // việc lấy của đơn trả đã DONE ngay tại điểm đang đứng, điểm giao trả ở cuối chuyến
        assertThat(count(
                        "select count(*) from dispatch.stop_tasks t join dispatch.work_items w"
                                + " on w.return_order_id = t.order_id"
                                + " where w.id = cast(:id as uuid) and t.status = 'DONE'"
                                + " and t.stop_id = cast('" + deliveryStopId + "' as uuid)",
                        workItemId))
                .isEqualTo(1);
        assertThat(count(
                        "select count(*) from ordering.orders where return_of_order_id = cast(:id as uuid)"
                                + " and type = 'RETURN'",
                        orderId))
                .isEqualTo(1);
    }

    private int count(String sql, String id) {
        return jdbc.sql(sql).param("id", id).query(Integer.class).single();
    }

    private static Map<String, Object> event(
            String type, String tripId, String stopId, String stopTaskId, Instant at, Map<String, Object> payload) {
        var event = new java.util.HashMap<String, Object>();
        event.put("eventId", UUID.randomUUID());
        event.put("type", type);
        event.put("tripId", tripId);
        event.put("stopId", stopId);
        event.put("stopTaskId", stopTaskId);
        event.put("deviceTime", at.toString());
        event.put("payload", payload);
        return event;
    }

    private String putJpeg() {
        String key = "proofs/" + company() + "/2026/12/" + UUID.randomUUID() + ".jpg";
        storage.putObject(FileStorage.Bucket.PROOFS, key, JPEG_BYTES, "image/jpeg");
        return key;
    }
}
