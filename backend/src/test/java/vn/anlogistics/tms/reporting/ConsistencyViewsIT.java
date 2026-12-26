package vn.anlogistics.tms.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.order.infrastructure.OrderSearchStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.reporting.domain.ConsistencyCheck;
import vn.anlogistics.tms.reporting.infrastructure.ConsistencyQueries;

/** ENG-111: năm view {@code reporting.v_check_*} chỉ báo dữ liệu thật sự lệch. */
class ConsistencyViewsIT extends IntegrationTestBase {

    private static final Instant START = Instant.parse("2026-12-01T01:00:00Z");

    @Autowired
    JdbcClient jdbc;

    @Autowired
    ConsistencyQueries queries;

    @Autowired
    OrderStore orders;

    @Autowired
    OrderSearchStore searchStore;

    private ReportingSamples data;
    private UUID customer;

    @BeforeEach
    void company() {
        data = new ReportingSamples(jdbc, UUID.randomUUID());
        customer = data.customer("Khách A");
    }

    @Test
    void BR04_pendingTaskOnAFinishedTripIsFound() {
        UUID bad = task(trip("COMPLETED"), order("DONE"), "PENDING");
        task(trip("COMPLETED"), order("DONE"), "DONE");
        task(trip("IN_PROGRESS"), order("IN_TRANSIT"), "PENDING");

        assertThat(items(ConsistencyCheck.PENDING_TASKS)).containsExactly(bad);
    }

    @Test
    void BR04_cancelledOrderWithAPendingTaskIsFoundButALateCancellationIsNot() {
        UUID bad = order("CANCELLED");
        task(trip("DISPATCHED"), bad, "PENDING");
        UUID late = order("CANCELLED");
        UUID trip = trip("IN_PROGRESS");
        task(trip, late, "PICKUP", "DONE");
        task(trip, late, "DELIVERY", "CANCELLED");

        assertThat(items(ConsistencyCheck.CANCELLED_ORDERS)).containsExactly(bad);
    }

    @Test
    void lostOrderIsFoundHoweverOldItIs() {
        UUID lost = order("ASSIGNED");
        UUID onTrip = order("ASSIGNED");
        task(trip("DISPATCHED"), onTrip, "PENDING");
        UUID handled = order("PICKING_UP");
        jdbc.sql("insert into dispatch.work_items (company_id, type, severity, title, order_id)"
                        + " values (?, 'STOP_ISSUE', 'NORMAL', 'Việc', ?)")
                .params(data.companyId, handled)
                .update();
        UUID parent = order("ASSIGNED");
        UUID child = order("UNASSIGNED");
        jdbc.sql("update ordering.orders set parent_order_id = ? where id = ?")
                .params(parent, child)
                .update();
        jdbc.sql("update ordering.orders set updated_at = ? where id = ?")
                .params(Timestamp.from(Instant.now().minus(Duration.ofDays(200))), lost)
                .update();

        assertThat(items(ConsistencyCheck.LOST_ORDERS)).containsExactly(lost);
        var now = Instant.now();
        assertThat(queries.find(ConsistencyCheck.LOST_ORDERS, now.minus(Duration.ofDays(60)), now))
                .extracting(ConsistencyQueries.Violation::itemId)
                .contains(lost);
    }

    /** Đơn chưa kết thúc, không ở chuyến nào: hoặc đang chờ xếp, hoặc bị bỏ quên, không có trường hợp thứ ba. */
    @Test
    void lostOrdersAreExactlyTheUnfinishedOnesThatAreNotWaiting() {
        var all = new ArrayList<UUID>();
        for (String status :
                List.of("UNASSIGNED", "RESCHEDULED", "ASSIGNED", "PICKING_UP", "IN_TRANSIT", "PARTIALLY_DONE")) {
            for (String pickup : List.of("UNPLANNED", "PLANNED", "DONE", "DONE_WITH_ISSUES", "FAILED", "REPLACED")) {
                for (String delivery : List.of("UNPLANNED", "PLANNED", "DONE", "FAILED")) {
                    UUID order = order(status);
                    UUID first = data.point(order, "PICKUP", 1, null, null, null);
                    setPoint(first, pickup.equals("REPLACED") ? "FAILED" : pickup);
                    if (pickup.equals("REPLACED")) {
                        data.point(order, "PICKUP", 2, first, null, null);
                    }
                    setPoint(data.point(order, "DELIVERY", 1, null, null, null), delivery);
                    all.add(order);
                }
            }
        }

        var waiting = searchStore.findWaiting(data.companyId, 1000).stream()
                .map(OrderSearchStore.WaitingRow::id)
                .toList();
        var lost = items(ConsistencyCheck.LOST_ORDERS);

        assertThat(waiting).isNotEmpty().doesNotContainAnyElementsOf(lost);
        assertThat(lost).isNotEmpty();
        var both = new ArrayList<>(waiting);
        both.addAll(lost);
        assertThat(both).containsExactlyInAnyOrderElementsOf(all);
    }

    @Test
    void BR14_tripKmThatDiffersBetweenModulesIsFound() {
        UUID same = completedTrip("100", "150.5");
        km(same, "50.5", "50.500");
        UUID factDiffers = completedTrip("100", "150");
        km(factDiffers, "60", "60");
        UUID snapshotDiffers = completedTrip("100", "150");
        km(snapshotDiffers, "50", "40");
        UUID noOdometer = completedTrip("100", null);
        km(noOdometer, "33.3", "33.3");
        UUID closed = completedTrip("100", "150");
        km(closed, "50", "40");
        lineInPeriod(closed, "CLOSED");
        UUID open = completedTrip("100", "150");
        km(open, "50", "40");
        lineInPeriod(open, "OPEN");

        assertThat(items(ConsistencyCheck.TRIP_KM)).containsExactlyInAnyOrder(factDiffers, snapshotDiffers, open);
    }

    @Test
    void BR09_overlapThatNobodyAcknowledgedIsFound() {
        UUID vehicle = data.vehicle("51C-200.00");
        UUID first = plannedTrip(vehicle, 0);
        UUID second = plannedTrip(vehicle, 4);
        plannedTrip(vehicle, 24); // không giao giờ
        plannedTrip(data.vehicle("51C-200.01"), 0); // xe khác

        assertThat(items(ConsistencyCheck.SHARED_RESOURCES)).singleElement().isIn(first, second);

        acknowledge(second, "DISPATCHED", 1);
        assertThat(items(ConsistencyCheck.SHARED_RESOURCES)).isEmpty();
        acknowledge(second, "ASSIGNED", 2, "NO_SHARE_CUSTOMER"); // gán lại: lần xác nhận cũ hết hiệu lực
        assertThat(items(ConsistencyCheck.SHARED_RESOURCES)).hasSize(1);
    }

    @Test
    void recentChangesAreLeftToTheEventsStillOnTheirWay() {
        UUID order = order("CANCELLED");
        task(trip("DISPATCHED"), order, "PENDING");
        var now = Instant.now();
        var from = now.minus(Duration.ofDays(60));

        assertThat(queries.find(ConsistencyCheck.CANCELLED_ORDERS, from, now.minus(Duration.ofMinutes(15))))
                .extracting(ConsistencyQueries.Violation::itemId)
                .doesNotContain(order);
        assertThat(queries.find(ConsistencyCheck.CANCELLED_ORDERS, from, now.plusSeconds(60)))
                .extracting(ConsistencyQueries.Violation::itemId)
                .contains(order);
    }

    @ParameterizedTest
    @EnumSource(ConsistencyCheck.class)
    void correctDataGivesNoViolation(ConsistencyCheck check) {
        UUID vehicle = data.vehicle("51C-200.00");
        task(plannedTrip(vehicle, 0), order("ASSIGNED"), "PENDING");
        plannedTrip(vehicle, 24);
        UUID done = completedTrip("100", "150");
        km(done, "50", "50");
        task(done, order("DONE"), "DONE");
        order("UNASSIGNED");

        assertThat(items(check)).isEmpty();
    }

    private List<UUID> items(ConsistencyCheck check) {
        return jdbc.sql("select item_id from " + check.view() + " where company_id = ?")
                .params(data.companyId)
                .query(UUID.class)
                .list();
    }

    private UUID order(String status) {
        return data.order(customer, status, false, START);
    }

    private UUID trip(String status) {
        return data.ownTrip(null, null, status, START, null, null, null);
    }

    private UUID completedTrip(String odometerStart, String odometerEnd) {
        return data.ownTrip(
                null, null, "COMPLETED", START, START.plus(Duration.ofHours(8)), odometerStart, odometerEnd);
    }

    private UUID plannedTrip(UUID vehicle, int fromHour) {
        UUID id = data.ownTrip(vehicle, null, "DRAFT", START, null, null, null);
        jdbc.sql("update dispatch.trips set planned_start_at = ?, planned_end_at = ? where id = ?")
                .params(
                        Timestamp.from(START.plus(Duration.ofHours(fromHour))),
                        Timestamp.from(START.plus(Duration.ofHours(fromHour + 8L))),
                        id)
                .update();
        acknowledge(id, "ASSIGNED", 0);
        return id;
    }

    /** Dòng lịch sử gán; không có mã nào thì {@code ASSIGNED} không xác nhận gì, {@code DISPATCHED} xác nhận trùng lịch. */
    private void acknowledge(UUID trip, String action, int hour, String... codes) {
        String warnings = codes.length > 0 ? codes[0] : action.equals("DISPATCHED") ? "SCHEDULE_OVERLAP" : "";
        jdbc.sql("insert into dispatch.trip_assignments (company_id, trip_id, action, occurred_at,"
                        + " acknowledged_warnings) values (?, ?, ?, ?, string_to_array(?, ','))")
                .params(data.companyId, trip, action, Timestamp.from(START.plus(Duration.ofHours(hour))), warnings)
                .update();
    }

    private UUID task(UUID trip, UUID order, String status) {
        return task(trip, order, "DELIVERY", status);
    }

    private UUID task(UUID trip, UUID order, String pointType, String status) {
        UUID point = data.point(order, pointType, 1, null, null, null);
        UUID id = data.task(data.stop(trip, null, false), order, point, null, 0, false, null);
        jdbc.sql("update dispatch.stop_tasks set status = ? where id = ?")
                .params(status, id)
                .update();
        return id;
    }

    private void setPoint(UUID point, String status) {
        jdbc.sql("update ordering.order_points set status = ? where id = ?")
                .params(status, point)
                .update();
    }

    private void km(UUID trip, String fact, String snapshot) {
        data.fact(trip, null, "TOTAL_KM", fact, "{}");
        jdbc.sql("insert into settlement.trip_snapshots (trip_id, company_id, facts_data) values (?, ?, ?::jsonb)")
                .params(
                        trip,
                        data.companyId,
                        "[{\"orderId\":null,\"stopId\":null,\"factType\":\"TOTAL_KM\",\"valueNumeric\":" + snapshot
                                + "}]")
                .update();
    }

    private void lineInPeriod(UUID trip, String status) {
        UUID order = order("DONE");
        UUID period = UUID.randomUUID();
        jdbc.sql("insert into settlement.settlement_periods (id, company_id, customer_id, contract_id, period_start,"
                        + " period_end, status) values (?, ?, ?, ?, '2026-12-01', '2026-12-31', ?)")
                .params(period, data.companyId, customer, UUID.randomUUID(), status)
                .update();
        jdbc.sql("insert into settlement.statement_lines (company_id, period_id, customer_id, order_id, trip_id, data)"
                        + " values (?, ?, ?, ?, ?, '{}')")
                .params(data.companyId, period, customer, order, trip)
                .update();
        jdbc.sql("insert into settlement.order_snapshots (order_id, company_id, trip_ids) values (?, ?, array[?])")
                .params(order, data.companyId, trip)
                .update();
    }
}
