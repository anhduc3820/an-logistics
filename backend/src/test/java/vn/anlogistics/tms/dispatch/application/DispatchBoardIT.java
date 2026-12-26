package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.dispatch.infrastructure.DispatchBoardQuery;

/** Màn hình điều phối và việc cần xử lý (DSP-03, BR-29) trên PostGIS thật. */
class DispatchBoardIT extends TripScenario {

    @Autowired
    UnseenTripJob job;

    @Autowired
    PlatformTransactionManager transactions;

    /** Cấm quét tuần tự thì kế hoạch chỉ còn quét tuần tự khi thiếu chỉ mục. */
    @Test
    void boardQueryUsesIndexes() {
        var plan = new TransactionTemplate(transactions).execute(status -> {
            jdbc.sql("set local enable_seqscan = off").update();
            return jdbc.sql("explain " + DispatchBoardQuery.TRIPS_SQL)
                    .param("companyId", company())
                    .param("from", java.sql.Timestamp.from(Instant.now()))
                    .param("to", java.sql.Timestamp.from(Instant.now().plus(Duration.ofDays(1))))
                    .param("today", true)
                    .query(String.class)
                    .list();
        });

        assertThat(String.join("\n", plan)).contains("Index").doesNotContain("Seq Scan");
    }

    @Test
    void boardShowsTripsOfTheVietnamDayAndWaitingOrders() {
        var dispatcher = login("DISPATCHER");
        String waiting = order(dispatcher, customer());
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        String start =
                as(dispatcher).get("/api/v1/trips/" + trip).then().extract().path("plannedStartAt");
        LocalDate day = LocalDate.ofInstant(Instant.parse(start), ZoneId.of("Asia/Ho_Chi_Minh"));

        as(dispatcher)
                .get("/api/v1/dispatch-board?date=" + day)
                .then()
                .statusCode(200)
                .body("trips.id", hasItem(trip))
                .body("trips.find { it.id == '" + trip + "' }.stopCount", equalTo(2))
                .body("waitingOrders.id", hasItem(waiting))
                .body("waitingOrders.find { it.id == '" + waiting + "' }.pickupAddress", equalTo("Kho Long Hậu"));
    }

    /** Đ-60: đơn đã lên hàng mà điểm giao chưa thuộc chuyến nào vẫn phải nằm trong danh sách chờ. */
    @Test
    void waitingListShowsLoadedOrdersWithAnUnplannedPoint() {
        var dispatcher = login("DISPATCHER");
        String loaded = order(dispatcher, customer());
        String onTheRoad = order(dispatcher, customer());
        String finished = order(dispatcher, customer());
        String notReady = order(dispatcher, customer());
        state(loaded, "IN_TRANSIT", "DONE", "UNPLANNED");
        state(onTheRoad, "IN_TRANSIT", "DONE", "IN_PROGRESS");
        state(finished, "DONE", "DONE", "DONE");
        state(notReady, "PICKING_UP", "FAILED", "UNPLANNED");

        as(dispatcher)
                .get("/api/v1/dispatch-board")
                .then()
                .statusCode(200)
                .body("waitingOrders.id", hasItem(loaded))
                .body("waitingOrders.find { it.id == '" + loaded + "' }.deliveryAddress", equalTo("Đại lý A"))
                .body("waitingOrders.id", not(hasItem(onTheRoad)))
                .body("waitingOrders.id", not(hasItem(finished)))
                .body("waitingOrders.id", not(hasItem(notReady)));
    }

    /** TC-310-I1: quá 200 đơn chờ thì danh sách bị cắt nhưng tổng số vẫn đúng (ENG-310). */
    @Test
    void waitingListIsCutAt200ButTheTotalIsNot() {
        var dispatcher = login("DISPATCHER");
        String first = order(dispatcher, customer());
        long before = waitingTotal(dispatcher);
        int copies = (int) Math.max(1, 201 - before);
        var columns = jdbc.sql("""
                        select string_agg(quote_ident(column_name), ',') from information_schema.columns
                        where table_schema = 'ordering' and table_name = 'orders'
                          and column_name not in ('id', 'code') and is_generated = 'NEVER'""").query(String.class).single();
        jdbc.sql("insert into ordering.orders (id, code, " + columns + ") select gen_random_uuid(), 'TC310-' || n, "
                        + columns + " from ordering.orders, generate_series(1, :copies) n where id = :id")
                .param("copies", copies)
                .param("id", UUID.fromString(first))
                .update();
        try {
            as(dispatcher)
                    .get("/api/v1/dispatch-board")
                    .then()
                    .statusCode(200)
                    .body("waitingOrders.size()", equalTo(200))
                    .body("waitingTotal", equalTo((int) (before + copies)));
        } finally {
            jdbc.sql("update ordering.orders set status = 'CANCELLED' where code like 'TC310-%'")
                    .update();
        }
    }

    private long waitingTotal(Session session) {
        return as(session)
                .get("/api/v1/dispatch-board")
                .then()
                .statusCode(200)
                .extract()
                .jsonPath()
                .getLong("waitingTotal");
    }

    private void state(String orderId, String order, String pickup, String delivery) {
        UUID id = UUID.fromString(orderId);
        jdbc.sql("update ordering.orders set status = :status where id = :id")
                .param("status", order)
                .param("id", id)
                .update();
        jdbc.sql("update ordering.order_points set status = case type when 'PICKUP' then :pickup else :delivery end"
                        + " where order_id = :id")
                .param("pickup", pickup)
                .param("delivery", delivery)
                .param("id", id)
                .update();
    }

    @Test
    void BR29_createsOneWorkItemPerDispatchAndDispatcherClosesIt() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver(), vehicle());
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/dispatch")
                .then()
                .statusCode(200);
        jdbc.sql("update dispatch.trips set dispatched_at = :at where id = :id")
                .param("at", java.sql.Timestamp.from(Instant.now().minus(Duration.ofMinutes(20))))
                .param("id", UUID.fromString(trip))
                .update();

        runJob();
        runJob();

        assertThat(workItems(trip)).hasSize(1);
        assertThat(jdbc.sql(
                                "select count(*) from audit.audit_log where action = 'WORK_ITEM_OPENED' and entity_id = :id")
                        .param("id", workItems(trip).getFirst())
                        .query(Long.class)
                        .single())
                .isOne();
        String item = workItems(trip).getFirst().toString();

        as(dispatcher)
                .body(Map.of("version", 0))
                .post("/api/v1/work-items/" + item + "/assign")
                .then()
                .statusCode(200)
                .body("status", equalTo("IN_PROGRESS"))
                .body("assigneeUserId", equalTo(dispatcher.userId().toString()));
        as(dispatcher)
                .body(Map.of("resolutionNote", "Đã gọi tài xế", "version", 0))
                .post("/api/v1/work-items/" + item + "/close")
                .then()
                .statusCode(409)
                .body("code", equalTo("VERSION_CONFLICT"));
        as(dispatcher)
                .body(Map.of("resolutionNote", "Đã gọi tài xế", "version", 1))
                .post("/api/v1/work-items/" + item + "/close")
                .then()
                .statusCode(200)
                .body("status", equalTo("CLOSED"));
        as(dispatcher)
                .body(Map.of("version", 2))
                .post("/api/v1/work-items/" + item + "/assign")
                .then()
                .statusCode(409)
                .body("code", equalTo("INVALID_STATE_TRANSITION"));
    }

    @Test
    void BR29_noAlertBeforeThresholdOrAfterSeen() {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver(), vehicle());
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/dispatch")
                .then()
                .statusCode(200);

        runJob();
        assertThat(workItems(trip)).isEmpty();

        jdbc.sql("update dispatch.trips set dispatched_at = :at, first_seen_at = now() where id = :id")
                .param("at", java.sql.Timestamp.from(Instant.now().minus(Duration.ofMinutes(20))))
                .param("id", UUID.fromString(trip))
                .update();
        runJob();
        assertThat(workItems(trip)).isEmpty();
    }

    /** ShedLock giữ khoá một lúc sau mỗi lần chạy nên xoá khoá trước khi gọi lại. */
    private void runJob() {
        jdbc.sql("update shared.shedlock set lock_until = timestamp '2000-01-01' where name = 'dispatch.unseenTrips'")
                .update();
        job.alert();
    }

    private List<UUID> workItems(String trip) {
        return jdbc.sql("select id from dispatch.work_items where trip_id = :id")
                .param("id", UUID.fromString(trip))
                .query(UUID.class)
                .list();
    }

    /** Đ-77: chuyến quá giờ dự kiến mà chưa xong vẫn hiện ở bảng hôm nay; ngày khác thì không. */
    @Test
    void DSP03_overdueRunningTripStaysOnTodaysBoard() {
        var dispatcher = login("DISPATCHER");
        String running = createTrip(dispatcher, order(dispatcher, customer()));
        String finished = createTrip(dispatcher, order(dispatcher, customer()));
        planLastWeek(running, "IN_PROGRESS");
        planLastWeek(finished, "COMPLETED");

        as(dispatcher)
                .get("/api/v1/dispatch-board")
                .then()
                .statusCode(200)
                .body("trips.id", hasItem(running))
                .body("trips.id", not(hasItem(finished)));
        LocalDate tomorrow = LocalDate.ofInstant(Instant.now(), ZoneId.of("Asia/Ho_Chi_Minh"))
                .plusDays(1);
        as(dispatcher)
                .get("/api/v1/dispatch-board?date=" + tomorrow)
                .then()
                .statusCode(200)
                .body("trips.id", not(hasItem(running)));
    }

    private void planLastWeek(String trip, String status) {
        jdbc.sql("""
                        update dispatch.trips
                        set status = :status, planned_start_at = now() - interval '7 days',
                            planned_end_at = now() - interval '6 days'
                        where id = :id""").param("status", status).param("id", UUID.fromString(trip)).update();
    }
}
