package vn.anlogistics.tms.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** Đăng ký đẩy trên PostgreSQL thật, gồm quyền {@code DELETE} của {@code tms_app} (P09-T04b). */
class PushSubscriptionIT extends TripScenario {

    @Test
    void oneSubscriptionPerDeviceAndCanBeRemoved() {
        var driver = driver();
        UUID device = UUID.randomUUID();
        register(driver, device, "https://push.example.com/" + UUID.randomUUID());
        register(driver, device, "https://push.example.com/" + UUID.randomUUID());
        assertThat(count(driver)).isEqualTo(1);

        as(driver.session())
                .delete("/api/v1/driver/push-subscriptions?deviceId=" + device)
                .then()
                .statusCode(204);

        assertThat(count(driver)).isZero();
    }

    @Test
    void PLT03_apnsAndWebSubscriptionsCoexistOnDifferentDevices() {
        var driver = driver();
        register(driver, UUID.randomUUID(), "https://push.example.com/" + UUID.randomUUID());
        registerApns(driver, UUID.randomUUID(), "ab".repeat(32)).statusCode(204);

        assertThat(count(driver)).isEqualTo(2);
        assertThat(jdbc.sql("select count(*) from identity.push_subscriptions where channel = 'APNS' and user_id = :id")
                        .param("id", driver.session().userId())
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void PLT03_reRegisteringApnsOnTheSameDeviceReplacesIt() {
        var driver = driver();
        UUID device = UUID.randomUUID();
        registerApns(driver, device, "ab".repeat(32)).statusCode(204);
        registerApns(driver, device, "cd".repeat(32)).statusCode(204);

        assertThat(count(driver)).isEqualTo(1);
    }

    @Test
    void PLT03_apnsWithoutValidTokenIsRejected() {
        var driver = driver();
        registerApns(driver, UUID.randomUUID(), "không-phải-hex").statusCode(422);
        as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID().toString(), "channel", "APNS"))
                .post("/api/v1/driver/push-subscriptions")
                .then()
                .statusCode(422);
        assertThat(count(driver)).isZero();
    }

    @Test
    void PLT03_webPushWithoutKeysIsRejected() {
        var driver = driver();
        as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID().toString(), "endpoint", "https://push.example.com/x"))
                .post("/api/v1/driver/push-subscriptions")
                .then()
                .statusCode(422);
    }

    private io.restassured.response.ValidatableResponse registerApns(Driver driver, UUID device, String token) {
        return as(driver.session())
                .body(Map.of("deviceId", device.toString(), "channel", "APNS", "apnsToken", token))
                .post("/api/v1/driver/push-subscriptions")
                .then();
    }

    private void register(Driver driver, UUID device, String endpoint) {
        as(driver.session())
                .body(Map.of("deviceId", device.toString(), "endpoint", endpoint, "p256dh", "k", "auth", "a"))
                .post("/api/v1/driver/push-subscriptions")
                .then()
                .statusCode(204);
    }

    private int count(Driver driver) {
        return jdbc.sql("select count(*) from identity.push_subscriptions where user_id = :id")
                .param("id", driver.session().userId())
                .query(Integer.class)
                .single();
    }
}
