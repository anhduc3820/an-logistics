package vn.anlogistics.tms.tracking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;

import io.restassured.response.Response;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import vn.anlogistics.tms.TripScenario;

/** Thiết bị giám sát hành trình (P14-T01; TRK-02) với nguồn giả lập. */
@TestPropertySource(properties = "tms.tracking.provider=simulated")
class DeviceTrackingIT extends TripScenario {

    @Test
    void mappedVehicleGetsDevicePositionsWithoutDuplicates() {
        var admin = login("ADMIN");
        UUID vehicle = vehicle();
        String device = "SIM-" + vehicle;

        put(admin, List.of(Map.of("deviceId", device, "vehicleId", vehicle.toString())))
                .then()
                .statusCode(200);
        // lớp kiểm thử khác có thể vừa hỏi nguồn: bỏ mốc để không phải chờ hết chu kỳ 30 giây
        jdbc.sql("update tracking.poll_state set polled_at = timestamptz '2000-01-01'")
                .update();

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(count(
                                "select count(*) from tracking.vehicle_last_positions "
                                        + "where vehicle_id = :v and source = 'DEVICE'",
                                vehicle))
                        .isEqualTo(1));
        assertThat(count(
                        "select count(*) - count(distinct recorded_at) from tracking.location_points "
                                + "where vehicle_id = :v and source = 'DEVICE'",
                        vehicle))
                .isZero();
        put(admin, List.of()).then().statusCode(200);
    }

    @Test
    void movingADeviceClosesTheOldMapping() {
        var admin = login("ADMIN");
        UUID first = vehicle();
        UUID second = vehicle();
        String device = "SIM-" + first;
        put(admin, List.of(Map.of("deviceId", device, "vehicleId", first.toString())))
                .then()
                .statusCode(200);
        put(admin, List.of(Map.of("deviceId", device, "vehicleId", second.toString())))
                .then()
                .statusCode(200);

        as(admin)
                .get("/api/v1/tracking/device-mappings")
                .then()
                .statusCode(200)
                .body("deviceId", hasItem(device))
                .body("findAll { it.deviceId == '" + device + "' }.vehicleId", contains(second.toString()));
        assertThat(count(
                        "select count(*) from tracking.device_mappings where vehicle_id = :v and active_to is not null",
                        first))
                .isEqualTo(1);
        put(admin, List.of()).then().statusCode(200);
    }

    private Response put(Session session, List<Map<String, String>> mappings) {
        return as(session).body(Map.of("mappings", mappings)).put("/api/v1/tracking/device-mappings");
    }

    private int count(String sql, UUID vehicle) {
        return jdbc.sql(sql).param("v", vehicle).query(Integer.class).single();
    }
}
