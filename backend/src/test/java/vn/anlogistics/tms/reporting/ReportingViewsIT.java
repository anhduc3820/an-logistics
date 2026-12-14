package vn.anlogistics.tms.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import vn.anlogistics.tms.IntegrationTestBase;

/** P16-T01: mỗi công thức ở tab 2 § Chỉ số vận hành một kiểm thử trên view (RPT-03, Đ-44). */
class ReportingViewsIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    private ReportingSamples data;
    // giữa trưa giờ Việt Nam hôm trước: mọi mốc cùng một ngày và nằm trong phân vùng vị trí đang có
    private final Instant start = Instant.now().truncatedTo(ChronoUnit.DAYS).minus(Duration.ofHours(19));

    @BeforeEach
    void company() {
        data = new ReportingSamples(jdbc, UUID.randomUUID());
    }

    private Instant after(long minutes) {
        return start.plus(Duration.ofMinutes(minutes));
    }

    private UUID completedTrip(UUID vehicleId, String odometerStart, String odometerEnd) {
        return data.ownTrip(vehicleId, null, "COMPLETED", start, after(60), odometerStart, odometerEnd);
    }

    private <T> T tripColumn(UUID tripId, String column, Class<T> type) {
        return jdbc.sql("select " + column + " from reporting.v_trips where trip_id = ?")
                .params(tripId)
                .query(type)
                .single();
    }

    private void odometerPhoto(UUID tripId, String eventType) {
        data.proof(data.event(tripId, eventType, start, start), null, "ODOMETER_PHOTO");
    }

    @Test
    void rpt03_kmValidNeedsBothOdometersPhotoAndNoAnomaly() {
        UUID vehicle = data.vehicle("51C-100.00");
        UUID valid = completedTrip(vehicle, "100", "200");
        UUID noEndPhoto = completedTrip(vehicle, "100", "200");
        UUID noEndKm = completedTrip(vehicle, "100", null);
        UUID anomaly = completedTrip(vehicle, "100", "200");
        for (UUID trip : List.of(valid, noEndKm, anomaly)) {
            odometerPhoto(trip, "TRIP_STARTED");
            odometerPhoto(trip, "TRIP_COMPLETED");
        }
        odometerPhoto(noEndPhoto, "TRIP_STARTED");
        data.fact(anomaly, null, "TOTAL_KM", "100", "{odometer_anomaly}");

        assertThat(tripColumn(valid, "km_valid", Boolean.class)).isTrue();
        assertThat(tripColumn(noEndPhoto, "km_valid", Boolean.class)).isFalse();
        assertThat(tripColumn(noEndKm, "km_valid", Boolean.class)).isFalse();
        assertThat(tripColumn(anomaly, "km_valid", Boolean.class)).isFalse();
        assertThat(tripColumn(anomaly, "has_exception", Boolean.class)).isTrue();
        assertThat(tripColumn(valid, "has_exception", Boolean.class)).isFalse();
    }

    @Test
    void rpt03_backfillAndDataReliabilityCountOwnTripsOnly() {
        UUID vehicle = data.vehicle("51C-100.00");
        UUID backfilled = completedTrip(vehicle, null, null);
        data.stop(backfilled, null, true);
        UUID outsourced = UUID.randomUUID();
        jdbc.sql("insert into dispatch.trips (id, company_id, code, kind, status, carrier_plate,"
                        + " carrier_driver_name, started_at, completed_at)"
                        + " values (?, ?, 'TRP-X', 'OUTSOURCED', 'COMPLETED', '50H-1', 'Tài xế ngoài', now(), now())")
                .params(outsourced, data.companyId)
                .update();

        assertThat(tripColumn(backfilled, "backfilled", Boolean.class)).isTrue();
        assertThat(tripColumn(outsourced, "kind", String.class)).isEqualTo("OUTSOURCED");
        assertThat(tripColumn(outsourced, "vehicle_plate", String.class)).isEqualTo("50H-1");
        assertThat(jdbc.sql("select trip_id from reporting.v_data_reliability where company_id = ?")
                        .params(data.companyId)
                        .query(UUID.class)
                        .list())
                .containsExactly(backfilled);
    }

    @Test
    void rpt03_evidenceCompleteRequiresEveryRequirement() {
        UUID customer = data.customer("Khách A");
        UUID trip = completedTrip(data.vehicle("51C-100.00"), null, null);
        UUID stop = data.stop(trip, after(10), false);
        UUID complete = deliveryTask(customer, stop, 2, true, "Người nhận");
        UUID missingPhoto = deliveryTask(customer, stop, 2, false, "Người nhận");
        UUID missingSignature = deliveryTask(customer, stop, 0, true, "Người nhận");
        UUID missingName = deliveryTask(customer, stop, 0, false, "  ");
        UUID event = data.event(trip, "TASK_COMPLETED", after(20), after(20));
        data.proof(event, complete, "PHOTO");
        data.proof(event, complete, "PHOTO");
        data.proof(event, complete, "SIGNATURE");
        data.proof(event, missingPhoto, "PHOTO");

        assertThat(jdbc.sql("select stop_task_id from reporting.v_delivery_tasks"
                                + " where company_id = ? and evidence_complete")
                        .params(data.companyId)
                        .query(UUID.class)
                        .list())
                .containsExactly(complete);
        assertThat(jdbc.sql("select stop_task_id from reporting.v_delivery_tasks"
                                + " where company_id = ? and not evidence_complete")
                        .params(data.companyId)
                        .query(UUID.class)
                        .list())
                .containsExactlyInAnyOrder(missingPhoto, missingSignature, missingName);
    }

    private UUID deliveryTask(UUID customer, UUID stop, int photos, boolean signature, String recipient) {
        UUID order = data.order(customer, "DONE", false, start);
        UUID point = data.point(order, "DELIVERY", 1, null, null, null);
        return data.task(stop, order, point, after(20), photos, signature, recipient);
    }

    @Test
    void rpt03_stopWindowIsIntersectionOfItsTasks() {
        UUID customer = data.customer("Khách A");
        UUID trip = completedTrip(data.vehicle("51C-100.00"), null, null);
        UUID stop = data.stop(trip, after(10), false);
        for (long[] window : new long[][] {{0, 60}, {5, 30}}) {
            UUID order = data.order(customer, "DONE", false, start);
            UUID point = data.point(order, "DELIVERY", 1, null, after(window[0]), after(window[1]));
            data.task(stop, order, point, after(20), 0, false, "A");
        }
        data.fact(trip, stop, "WAIT_MIN", "12.5", "{}");

        var row = jdbc.sql("select window_from, window_to, wait_min, handling_min from reporting.v_stop_times"
                        + " where stop_id = ?")
                .params(stop)
                .query()
                .singleRow();
        assertThat(((java.sql.Timestamp) row.get("window_from")).toInstant()).isEqualTo(after(5));
        assertThat(((java.sql.Timestamp) row.get("window_to")).toInstant()).isEqualTo(after(30));
        assertThat(row.get("wait_min")).hasToString("12.500");
        assertThat(row.get("handling_min")).isNull();
    }

    @Test
    void rpt03_firstAttemptExcludesRetriedOrders() {
        UUID customer = data.customer("Khách A");
        UUID first = data.order(customer, "DONE", false, start);
        data.point(first, "DELIVERY", 1, null, null, null);
        UUID retried = data.order(customer, "DONE", false, start);
        UUID failed = data.point(retried, "DELIVERY", 1, null, null, null);
        jdbc.sql("update ordering.order_points set failure_party = 'CUSTOMER' where id = ?")
                .params(failed)
                .update();
        data.point(retried, "DELIVERY", 2, failed, null, null);

        assertThat(orderColumn(first, "first_attempt_success")).isTrue();
        assertThat(orderColumn(first, "customer_rescheduled")).isFalse();
        assertThat(orderColumn(retried, "first_attempt_success")).isFalse();
        assertThat(orderColumn(retried, "customer_rescheduled")).isTrue();
    }

    private boolean orderColumn(UUID orderId, String column) {
        return jdbc.sql("select " + column + " from reporting.v_orders where order_id = ?")
                .params(orderId)
                .query(Boolean.class)
                .single();
    }

    @Test
    void rpt03_businessDateCutsAtConfiguredTime() {
        // 01:30 ngày 11/12 giờ Việt Nam: vẫn là ca đêm của ngày 10/12
        assertThat(businessDate("2026-12-10T18:30:00Z")).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(businessDate("2026-12-10T21:00:00Z")).isEqualTo(LocalDate.of(2026, 12, 11));

        jdbc.sql("insert into settings.settings (company_id, key, value)"
                        + " values (?, 'business_day.cutoff_time', '\"00:00\"'::jsonb)")
                .params(data.companyId)
                .update();
        assertThat(businessDate("2026-12-10T18:30:00Z")).isEqualTo(LocalDate.of(2026, 12, 11));
    }

    private LocalDate businessDate(String instant) {
        return jdbc.sql("select reporting.business_date(?, ?::timestamptz)")
                .params(data.companyId, instant)
                .query(LocalDate.class)
                .single();
    }

    @Test
    void rpt03_paperworkOnTimeFollowsSetting() {
        UUID customer = data.customer("Khách A");
        UUID trip = completedTrip(data.vehicle("51C-100.00"), null, null);
        UUID stop = data.stop(trip, after(10), false);
        UUID nextDay = paperworkOrder(customer, stop, after(20).plus(Duration.ofDays(1)));
        UUID threeDays = paperworkOrder(customer, stop, after(20).plus(Duration.ofDays(3)));
        UUID missing = paperworkOrder(customer, stop, null);

        assertThat(orderColumn(nextDay, "paperwork_required")).isTrue();
        assertThat(orderColumn(nextDay, "paperwork_on_time")).isTrue();
        assertThat(orderColumn(threeDays, "paperwork_on_time")).isFalse();
        assertThat(orderColumn(missing, "paperwork_on_time")).isFalse();

        jdbc.sql("insert into settings.settings (company_id, key, value)"
                        + " values (?, 'paperwork.on_time_days', '7'::jsonb)")
                .params(data.companyId)
                .update();
        assertThat(orderColumn(threeDays, "paperwork_on_time")).isTrue();
    }

    private UUID paperworkOrder(UUID customer, UUID stop, Instant receivedAt) {
        UUID order = data.order(customer, "DONE", true, start);
        UUID point = data.point(order, "DELIVERY", 1, null, null, null);
        data.task(stop, order, point, after(20), 0, false, "A");
        data.paperwork(order, customer, receivedAt);
        return order;
    }

    @Test
    void rpt03_emptyAndTotalKmComeFromTripFacts() {
        UUID trip = completedTrip(data.vehicle("51C-100.00"), null, null);
        data.fact(trip, null, "TOTAL_KM", "120", "{}");
        data.fact(trip, null, "EMPTY_KM", "30", "{}");

        assertThat(tripColumn(trip, "total_km", java.math.BigDecimal.class)).isEqualByComparingTo("120");
        assertThat(tripColumn(trip, "empty_km", java.math.BigDecimal.class)).isEqualByComparingTo("30");
    }

    @Test
    void rpt03_dataReliabilityCountsDeviceMinutesAndSyncWithinTwoMinutes() {
        UUID vehicle = data.vehicle("51C-100.00");
        UUID trip = completedTrip(vehicle, null, null);
        data.devicePoint(vehicle, after(1));
        data.devicePoint(vehicle, after(1).plusSeconds(20));
        data.devicePoint(vehicle, after(2));
        data.devicePoint(vehicle, after(90));
        data.event(trip, "TRIP_STARTED", start, start.plusSeconds(120));
        data.event(trip, "TRIP_COMPLETED", after(60), after(63));

        var row = jdbc.sql("select running_minutes, device_position_minutes, events_total, events_synced_2min"
                        + " from reporting.v_data_reliability where trip_id = ?")
                .params(trip)
                .query()
                .singleRow();
        assertThat(row.get("running_minutes")).isEqualTo(60L);
        assertThat(row.get("device_position_minutes")).isEqualTo(2L);
        assertThat(row.get("events_total")).isEqualTo(2L);
        assertThat(row.get("events_synced_2min")).isEqualTo(1L);
    }

    @Test
    void rpt03_cancelledTripsAndOrdersExcluded() {
        UUID customer = data.customer("Khách A");
        UUID cancelledTrip = data.ownTrip(data.vehicle("51C-100.00"), null, "CANCELLED", start, after(60), null, null);
        UUID stop = data.stop(cancelledTrip, after(10), false);
        deliveryTask(customer, stop, 0, false, "A");
        data.order(customer, "CANCELLED", false, start);

        assertThat(count("v_trips")).isZero();
        assertThat(count("v_delivery_tasks")).isZero();
        assertThat(count("v_stop_times")).isZero();
        assertThat(jdbc.sql("select count(*) from reporting.v_orders o join ordering.orders x on x.id = o.order_id"
                                + " where x.company_id = ? and x.status = 'CANCELLED'")
                        .params(data.companyId)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    /** Đơn có một việc giao trên chuyến, tạo ở phút 0; việc được xếp lên chuyến ở phút {@code addedAt}. */
    private UUID orderOnTrip(UUID tripId, long addedAt) {
        UUID customer = data.customer("Khách A");
        UUID stop = data.stop(tripId, null, false);
        UUID order = data.order(customer, "DONE", false, start);
        UUID task = data.task(stop, order, data.point(order, "DELIVERY", 1, null, null, null), null, 0, false, null);
        jdbc.sql("update dispatch.stop_tasks set created_at = ? where id = ?")
                .params(java.sql.Timestamp.from(after(addedAt)), task)
                .update();
        return order;
    }

    private List<java.math.BigDecimal> dispatchMinutes(UUID orderId) {
        return jdbc.sql("select dispatch_minutes from reporting.v_dispatch_times where order_id = ?")
                .params(orderId)
                .query(java.math.BigDecimal.class)
                .list();
    }

    @Test
    void rpt03_dispatchTimeIsFirstDispatchEvenAfterRecall() {
        // thu hồi xoá dispatched_at của chuyến, lịch sử gán vẫn giữ lần gửi đầu
        UUID trip = data.ownTrip(data.vehicle("51C-100.00"), null, "DRAFT", after(1), null, null, null);
        jdbc.sql("update dispatch.trips set dispatched_at = null where id = ?")
                .params(trip)
                .update();
        UUID order = orderOnTrip(trip, 5);
        data.assignment(trip, "DISPATCHED", after(30));
        data.assignment(trip, "RECALLED", after(40));
        data.assignment(trip, "DISPATCHED", after(90));

        assertThat(dispatchMinutes(order))
                .singleElement()
                .satisfies(m -> assertThat(m).isEqualByComparingTo("30"));
    }

    @Test
    void rpt03_dispatchTimeOfTaskAddedLaterAndOutsourcedTrip() {
        UUID dispatched = data.ownTrip(data.vehicle("51C-100.00"), null, "DISPATCHED", after(10), null, null, null);
        data.assignment(dispatched, "DISPATCHED", after(10));
        UUID addedLater = orderOnTrip(dispatched, 45);
        UUID outsourced = UUID.randomUUID();
        jdbc.sql("insert into dispatch.trips (id, company_id, code, kind, status, carrier_plate,"
                        + " carrier_driver_name, started_at)"
                        + " values (?, ?, 'TRP-Y', 'OUTSOURCED', 'IN_PROGRESS', '50H-2', 'Tài xế ngoài', ?)")
                .params(outsourced, data.companyId, java.sql.Timestamp.from(after(20)))
                .update();
        UUID byCarrier = orderOnTrip(outsourced, 5);

        assertThat(dispatchMinutes(addedLater))
                .singleElement()
                .satisfies(m -> assertThat(m).isEqualByComparingTo("45"));
        assertThat(dispatchMinutes(byCarrier))
                .singleElement()
                .satisfies(m -> assertThat(m).isEqualByComparingTo("20"));
    }

    @Test
    void rpt03_removedTaskDoesNotCountAsDispatched() {
        UUID trip = data.ownTrip(data.vehicle("51C-100.00"), null, "DISPATCHED", after(10), null, null, null);
        UUID order = orderOnTrip(trip, 5);
        jdbc.sql("update dispatch.stop_tasks set status = 'CANCELLED' where order_id = ?")
                .params(order)
                .update();
        data.assignment(trip, "DISPATCHED", after(10));

        assertThat(dispatchMinutes(order)).isEmpty();
    }

    @Test
    void rpt03_transferredTripWaitAndHandlingComeFromStopTimes() {
        UUID trip = data.ownTrip(data.vehicle("51C-100.00"), null, "TRANSFERRED", start, null, null, null);
        UUID stop = data.stop(trip, after(10), false);
        jdbc.sql("update dispatch.stops set work_started_at = ? where id = ?")
                .params(java.sql.Timestamp.from(after(25)), stop)
                .update();
        deliveryTask(data.customer("Khách A"), stop, 0, false, "A");
        jdbc.sql("update dispatch.stop_tasks set completed_at = ? where stop_id = ?")
                .params(java.sql.Timestamp.from(after(65)), stop)
                .update();

        var row = jdbc.sql("select wait_min, handling_min from reporting.v_stop_times where stop_id = ?")
                .params(stop)
                .query()
                .singleRow();
        assertThat(row.get("wait_min")).hasToString("15.000");
        assertThat(row.get("handling_min")).hasToString("40.000");
    }

    private long count(String view) {
        return jdbc.sql("select count(*) from reporting." + view + " where company_id = ?")
                .params(data.companyId)
                .query(Long.class)
                .single();
    }

    @Test
    void rpt03_readonlyRoleReadsViewsButNotLocationPoints() {
        var readonly = JdbcClient.create(new DriverManagerDataSource(POSTGIS.getJdbcUrl(), "tms_readonly", "readonly"));

        assertThat(readonly.sql("select count(*) from reporting.v_data_reliability")
                        .query(Long.class)
                        .single())
                .isNotNegative();
        assertThatThrownBy(() -> readonly.sql("select count(*) from tracking.location_points")
                        .query(Long.class)
                        .single())
                .rootCause()
                .hasMessageContaining("permission denied");
    }
}
