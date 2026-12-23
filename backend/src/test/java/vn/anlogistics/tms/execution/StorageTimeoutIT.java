package vn.anlogistics.tms.execution;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.lessThan;
import static org.hamcrest.Matchers.notNullValue;

import io.restassured.response.Response;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.shared.SlowStorageServer;

/** TC-602-I1 (T-15): kho ảnh chậm 15 giây; lô sự kiện dừng trong thời hạn, yêu cầu khác vẫn chạy. */
class StorageTimeoutIT extends TripScenario {

    private static final SlowStorageServer STORAGE = new SlowStorageServer(Duration.ofSeconds(15), 200);

    @DynamicPropertySource
    static void slowStorage(DynamicPropertyRegistry registry) {
        registry.add("tms.storage.mode", () -> "s3");
        registry.add("tms.storage.s3.endpoint", STORAGE::url);
        registry.add("tms.storage.s3.access-key", () -> "test");
        registry.add("tms.storage.s3.secret-key", () -> "test");
    }

    @AfterAll
    static void stopStorage() {
        STORAGE.close();
    }

    @Test
    void slowStorageAnswers503WithinTheLimitAndOtherRequestsContinue() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String tripId = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, tripId, driver, vehicle());
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, tripId)))
                .post("/api/v1/trips/" + tripId + "/dispatch")
                .then()
                .statusCode(200);
        String photo = "proofs/" + company() + "/2026/12/" + UUID.randomUUID() + ".jpg";
        var now = Instant.now();
        var accepted = event("TRIP_ACCEPTED", tripId, now.minusSeconds(5), Map.of());
        var started = event("TRIP_STARTED", tripId, now, Map.of("odometerKm", 1000, "odometerPhotoKey", photo));

        var batch = CompletableFuture.supplyAsync(() -> send(driver, List.of(accepted, started)));
        Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> STORAGE.requests() > 0);
        as(dispatcher).get("/api/v1/me").then().statusCode(200).time(lessThan(3L), SECONDS);
        assertThat(batch).isNotDone();

        batch.join()
                .then()
                .statusCode(503)
                .header("Retry-After", notNullValue())
                .body("code", equalTo("SERVICE_UNAVAILABLE"))
                .time(lessThan(14L), SECONDS);
    }

    private Response send(Driver driver, List<Map<String, Object>> events) {
        return as(driver.session())
                .body(Map.of("deviceId", UUID.randomUUID().toString(), "events", events))
                .post("/api/v1/driver/events:batch");
    }

    private static Map<String, Object> event(String type, String tripId, Instant at, Map<String, Object> payload) {
        return Map.of(
                "eventId", UUID.randomUUID().toString(),
                "type", type,
                "tripId", tripId,
                "deviceTime", at.toString(),
                "payload", payload);
    }
}
