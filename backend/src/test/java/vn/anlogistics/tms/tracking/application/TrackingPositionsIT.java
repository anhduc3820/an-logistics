package vn.anlogistics.tms.tracking.application;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.TestWebSecurityConfig;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;
import vn.anlogistics.tms.shared.events.execution.PhoneLocationsRecorded;
import vn.anlogistics.tms.shared.events.identity.ConsentGranted;
import vn.anlogistics.tms.shared.events.identity.ConsentWithdrawn;

/** TRK-01, BR-28: phân vùng tháng, ghi vị trí điện thoại theo đồng ý, bản đồ đội xe (tab 3 § Vị trí, Đ-09, Đ-24). */
@Import(TestWebSecurityConfig.class)
class TrackingPositionsIT extends IntegrationTestBase {

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PolicyReloader reloader;

    @Autowired
    PhoneLocationsListener phone;

    @Autowired
    TrackingConsentListener consent;

    private UUID company() {
        return jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
    }

    private PhoneLocationsRecorded locations(UUID company, UUID driver, UUID vehicle, Instant at) {
        return new PhoneLocationsRecorded(
                1,
                UUID.randomUUID(),
                at,
                company,
                driver,
                UUID.randomUUID(),
                vehicle,
                UUID.randomUUID(),
                List.of(new PhoneLocationsRecorded.Point(at, 10.8, 106.7, 12)));
    }

    private boolean consentActive(UUID user) {
        return jdbc.sql(
                        "select exists (select 1 from tracking.consent_lookup where user_id = :u and withdrawn_at is null)")
                .param("u", user)
                .query(Boolean.class)
                .single();
    }

    private long points(UUID driver) {
        return jdbc.sql("select count(*) from tracking.location_points where driver_id = :d and source = 'PHONE'")
                .param("d", driver)
                .query(Long.class)
                .single();
    }

    @Test
    void ensurePartitionsCreatesTwoMonthsAhead() {
        jdbc.sql("select tracking.ensure_location_partitions(2)")
                .query(Integer.class)
                .single();
        var future = Instant.now().plusSeconds(55L * 24 * 3600);
        jdbc.sql("""
                        insert into tracking.location_points (company_id, source, recorded_at, geo)
                        values (:c, 'PHONE', :at, ST_SetSRID(ST_MakePoint(106.7, 10.8), 4326)::geography)""").param("c", company()).param("at", Timestamp.from(future)).update();
        assertThat(jdbc.sql("select tracking.ensure_location_partitions(2)")
                        .query(Integer.class)
                        .single())
                .isZero(); // gọi lại không tạo thêm
    }

    @Test
    void BR28_trackingStoresPhonePointsWhileConsentedAndDropsAfterWithdraw() {
        var company = company();
        var driver = UUID.randomUUID();
        var vehicle = UUID.randomUUID();
        var now = Instant.now();
        consent.onConsentGranted(new ConsentGranted(UUID.randomUUID(), now, company, 1, driver, "1.0", now));

        // listener có @ApplicationModuleListener nên chạy bất đồng bộ: chờ thay vì khẳng định ngay
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(consentActive(driver)).isTrue());
        phone.onPhoneLocationsRecorded(locations(company, driver, vehicle, now));
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(points(driver)).isEqualTo(1));
        assertThat(jdbc.sql("select count(*) from tracking.vehicle_last_positions where vehicle_id = :v")
                        .param("v", vehicle)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);

        consent.onConsentWithdrawn(new ConsentWithdrawn(UUID.randomUUID(), now, company, 1, driver, "1.0", now));
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(consentActive(driver)).isFalse());
        phone.onPhoneLocationsRecorded(locations(company, driver, vehicle, now.plusSeconds(30)));
        await().during(Duration.ofSeconds(1))
                .atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(points(driver)).isEqualTo(1)); // điểm sau khi rút đồng ý không được ghi
    }

    @Test
    void fleetMapReturnsLatestPositionPerVehicleToMapViewersOnly() {
        var company = company();
        var vehicle = UUID.randomUUID();
        jdbc.sql("""
                        insert into tracking.vehicle_last_positions (vehicle_id, company_id, source, recorded_at, geo)
                        values (:v, :c, 'PHONE', now(), ST_SetSRID(ST_MakePoint(106.7, 10.8), 4326)::geography)""").param("v", vehicle).param("c", company).update();
        var dispatcher = TestAccounts.create(jdbc, reloader, company, "DISPATCHER");
        var driver = TestAccounts.create(jdbc, reloader, company, "DRIVER");

        given().port(port)
                .header(TestWebSecurityConfig.TEST_USER_HEADER, dispatcher.toString())
                .header(TestWebSecurityConfig.TEST_COMPANY_HEADER, company.toString())
                .get("/api/v1/fleet-map")
                .then()
                .statusCode(200)
                .body("find { it.vehicleId == '" + vehicle + "' }.source", equalTo("PHONE"))
                .body("findAll { it.vehicleId == '" + vehicle + "' }", hasSize(1));
        given().port(port)
                .header(TestWebSecurityConfig.TEST_USER_HEADER, driver.toString())
                .header(TestWebSecurityConfig.TEST_COMPANY_HEADER, company.toString())
                .get("/api/v1/fleet-map")
                .then()
                .statusCode(403);
    }
}
