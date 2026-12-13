package vn.anlogistics.tms.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/**
 * P16-T02: số liệu theo từng chiều nhóm và xuất Excel (RPT-03, Đ-44). Dữ liệu đặt ở tháng 3/2020 để không lẫn với
 * chuyến của kiểm thử khác cùng công ty.
 */
class ReportApiIT extends TripScenario {

    private static final String MARCH = "?from=2020-03-01&to=2020-03-31";

    private record Seed(UUID customerId, UUID vehicleId, UUID driverId) {}

    /** Một chuyến xe công ty ngày 10/03/2020: đến đúng khung, một việc giao thiếu ảnh. */
    private Seed seed(String month) {
        var data = new ReportingSamples(jdbc, company());
        UUID customer = data.customer("Khách báo cáo " + month);
        UUID vehicle = data.vehicle("RPT-" + month);
        UUID driver = data.driver("Tài xế báo cáo " + month);
        Instant start = Instant.parse("2020-" + month + "-10T01:00:00Z");
        UUID trip = data.ownTrip(vehicle, driver, "COMPLETED", start, start.plusSeconds(7200), "100", "180");
        UUID stop = data.stop(trip, start.plusSeconds(3600), false);
        UUID order = data.order(customer, "DONE", false, start.minusSeconds(3600));
        UUID point = data.point(order, "DELIVERY", 1, null, start, start.plusSeconds(3000));
        data.task(stop, order, point, start.plusSeconds(4000), 1, false, "Người nhận");
        data.fact(trip, null, "TOTAL_KM", "80", "{}");
        data.fact(trip, null, "EMPTY_KM", "20", "{}");
        data.fact(trip, stop, "WAIT_MIN", "15", "{}");
        return new Seed(customer, vehicle, driver);
    }

    @Test
    void rpt03_operationsGroupedByEachDimension() {
        var director = login("DIRECTOR");
        Seed seed = seed("03");

        as(director)
                .get("/api/v1/reports/operations" + MARCH)
                .then()
                .statusCode(200)
                .body("groupBy", equalTo("DAY"))
                .body("rows.key", contains("2020-03-10"))
                .body("rows[0].completedTrips", equalTo(1))
                .body("rows[0].evidenceComplete.numerator", equalTo(0))
                .body("rows[0].evidenceComplete.denominator", equalTo(1))
                // đến lúc 60 phút, khung đóng ở phút 50, dung sai 15
                .body("rows[0].onTime.numerator", equalTo(1))
                .body("rows[0].vehicleUsedDays", equalTo(1));

        as(director)
                .get("/api/v1/reports/operations" + MARCH + "&groupBy=VEHICLE")
                .then()
                .statusCode(200)
                .body("rows.key", contains(seed.vehicleId().toString()))
                .body("rows[0].label", equalTo("RPT-03"));

        as(director)
                .get("/api/v1/reports/operations" + MARCH + "&groupBy=DRIVER")
                .then()
                .statusCode(200)
                .body("rows.key", contains(seed.driverId().toString()))
                .body("rows[0].label", equalTo("Tài xế báo cáo 03"))
                .body("rows[0].vehicleUsedDays", nullValue());

        as(director)
                .get("/api/v1/reports/operations" + MARCH + "&groupBy=CUSTOMER")
                .then()
                .statusCode(200)
                .body("rows.key", contains(seed.customerId().toString()))
                .body("rows[0].completedTrips", equalTo(1))
                .body("rows[0].totalKm", nullValue())
                .body("rows[0].emptyKm", nullValue());
    }

    /** Xe chạy trong kỳ nhưng chuyến hoàn thành sau kỳ vẫn có dòng sử dụng xe (Đ-44). */
    @Test
    void rpt03_vehicleStillRunningAtPeriodEndIsListed() {
        var data = new ReportingSamples(jdbc, company());
        UUID vehicle = data.vehicle("RPT-05");
        data.ownTrip(
                vehicle,
                null,
                "COMPLETED",
                Instant.parse("2020-05-30T01:00:00Z"),
                Instant.parse("2020-06-02T01:00:00Z"),
                null,
                null);

        as(login("DIRECTOR"))
                .get("/api/v1/reports/operations?from=2020-05-01&to=2020-05-31&groupBy=VEHICLE")
                .then()
                .statusCode(200)
                .body("rows.key", contains(vehicle.toString()))
                .body("rows[0].label", equalTo("RPT-05"))
                .body("rows[0].completedTrips", equalTo(0))
                .body("rows[0].vehicleUsedDays", equalTo(2));
    }

    @Test
    void rpt03_kpisForThePeriod() {
        var dispatcher = login("DISPATCHER");
        seed("04");

        as(dispatcher)
                .get("/api/v1/reports/kpis?from=2020-04-01&to=2020-04-30")
                .then()
                .statusCode(200)
                .body("completedTrips", equalTo(1))
                .body("evidenceComplete.targetPercent", equalTo(98))
                .body("evidenceComplete.value.percent", equalTo(0.0f))
                .body("kmValid.value.numerator", equalTo(0))
                .body("emptyKm.value.percent", equalTo(25.0f))
                .body("firstAttempt.value.denominator", equalTo(1))
                .body("paperworkOnTime.value.percent", nullValue())
                .body("durations", hasSize(1))
                .body("durations[0].waitMedianMin", equalTo(15.0f))
                .body("durations[0].locationName", nullValue());
    }

    @Test
    void rpt03_rejectsReversedRange() {
        as(login("DIRECTOR"))
                .get("/api/v1/reports/kpis?from=2020-03-31&to=2020-03-01")
                .then()
                .statusCode(422)
                .body("code", equalTo("VALIDATION_FAILED"));
    }

    @Test
    void rpt03_exportCreatesDownloadableJobForDirectorOnly() {
        var director = login("DIRECTOR");

        String jobId = as(director)
                .get("/api/v1/reports/operations/export" + MARCH + "&groupBy=VEHICLE")
                .then()
                .statusCode(200)
                .body("status", equalTo("DONE"))
                .extract()
                .path("jobId");
        assertThat(jobId).isNotBlank();

        as(director).get("/api/v1/exports/" + jobId).then().statusCode(200).body("kind", equalTo("REPORT_XLSX"));

        as(login("DISPATCHER"))
                .get("/api/v1/reports/operations/export" + MARCH)
                .then()
                .statusCode(403);
    }
}
