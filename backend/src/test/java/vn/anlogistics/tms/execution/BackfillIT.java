package vn.anlogistics.tms.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;

import io.restassured.response.Response;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.anlogistics.tms.TripScenario;
import vn.anlogistics.tms.shared.FileStorage;

/** Nhập bù thay tài xế (P14-T03; DSP-05, DSP-06, BR-18, Đ-24, Đ-42). */
class BackfillIT extends TripScenario {

    private static final byte[] JPEG_BYTES =
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4};

    @Autowired
    FileStorage storage;

    @Test
    void BR18_backfillFlagsStopAndEvents() {
        var dispatcher = login("DISPATCHER");
        var driver = driver();
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assign(dispatcher, trip, driver, vehicle());
        dispatch(dispatcher, trip);
        String stop = stopIds(dispatcher, trip).get(0);
        String task = taskId(dispatcher, trip, 0);

        List<Map<String, Object>> events = new ArrayList<>();
        events.add(event("TRIP_STARTED", null, null, 0, Map.of("odometerKm", 12000)));
        events.add(event("STOP_ARRIVED", stop, null, 1, Map.of()));
        events.add(event("STOP_WORK_STARTED", stop, null, 2, Map.of("handledBy", "WAREHOUSE")));
        events.add(event("TASK_COMPLETED", stop, task, 3, Map.of("recipientName", "Chị Sáu")));

        backfill(dispatcher, trip, "NO_PHONE", "Điện thoại hỏng", List.of(photo()), events)
                .then()
                .statusCode(200)
                .body("results.result", everyItem(org.hamcrest.Matchers.startsWith("APPLIED")))
                .body("results[0].flags", hasItem("backfilled"));

        assertThat(jdbc.sql("select backfilled from dispatch.stops where id = :id")
                        .param("id", UUID.fromString(stop))
                        .query(Boolean.class)
                        .single())
                .isTrue();
        var rows = jdbc.sql("""
                        select source, entered_by, driver_id from execution.driver_events where trip_id = :trip""").param("trip", UUID.fromString(trip)).query().listOfRows();
        assertThat(rows).hasSize(4).allSatisfy(row -> {
            assertThat(row.get("source")).isEqualTo("BACKFILL");
            assertThat(row.get("entered_by")).isEqualTo(dispatcher.userId());
            assertThat(row.get("driver_id")).isEqualTo(driver.driverId());
        });
        assertThat(jdbc.sql("""
                        select count(*) from execution.proofs p join execution.driver_events e on e.id = p.event_id
                        where e.trip_id = :trip and p.kind = 'DOCUMENT_PHOTO'""")
                        .param("trip", UUID.fromString(trip))
                        .query(Integer.class)
                        .single())
                .isEqualTo(4);
    }

    @Test
    void outsourcedTripIsBackfilledToCompletedWithoutOdometerAndReplayIsNotDuplicated() {
        var dispatcher = login("DISPATCHER");
        String trip = createOutsourcedTrip(dispatcher, carrier(), order(dispatcher, customer()));
        dispatch(dispatcher, trip);
        List<String> stops = stopIds(dispatcher, trip);

        List<Map<String, Object>> events = new ArrayList<>();
        for (int i = 0; i < stops.size(); i++) {
            String stop = stops.get(i);
            events.add(event("STOP_ARRIVED", stop, null, i * 10, Map.of()));
            events.add(event("STOP_WORK_STARTED", stop, null, i * 10 + 1, Map.of("handledBy", "WAREHOUSE")));
            events.add(event(
                    "TASK_COMPLETED",
                    stop,
                    taskId(dispatcher, trip, i),
                    i * 10 + 2,
                    Map.of("recipientName", "Chị Sáu", "paperworkCollected", true)));
            events.add(event("STOP_DEPARTED", stop, null, i * 10 + 3, Map.of()));
        }
        events.add(event("TRIP_COMPLETED", null, null, 100, Map.of()));
        List<String> photos = List.of(photo());

        backfill(dispatcher, trip, "OUTSOURCED", null, photos, events)
                .then()
                .statusCode(200)
                .body("results.result", everyItem(org.hamcrest.Matchers.startsWith("APPLIED")));
        as(dispatcher).get("/api/v1/trips/" + trip).then().body("status", equalTo("COMPLETED"));

        backfill(dispatcher, trip, "OUTSOURCED", null, photos, events)
                .then()
                .statusCode(200)
                .body("results", org.hamcrest.Matchers.hasSize(events.size()));
        assertThat(jdbc.sql("select count(*) from execution.driver_events where trip_id = :trip")
                        .param("trip", UUID.fromString(trip))
                        .query(Integer.class)
                        .single())
                .isEqualTo(events.size());
    }

    @Test
    void BR18_backfillNeedsReasonAndDocumentPhoto() {
        var dispatcher = login("DISPATCHER");
        String trip = createOutsourcedTrip(dispatcher, carrier(), order(dispatcher, customer()));
        dispatch(dispatcher, trip);
        var events = List.of(event("STOP_ARRIVED", stopIds(dispatcher, trip).get(0), null, 0, Map.of()));

        backfill(dispatcher, trip, null, null, List.of(photo()), events)
                .then()
                .statusCode(422)
                .body("errors.code", contains("REASON_REQUIRED"));
        backfill(dispatcher, trip, "OUTSOURCED", null, List.of(), events)
                .then()
                .statusCode(422)
                .body("errors.code", contains("DOCUMENT_PHOTO_REQUIRED"));
    }

    @Test
    void BR18_onlyBackfillPermissionCanBackfill() {
        var dispatcher = login("DISPATCHER");
        String trip = createOutsourcedTrip(dispatcher, carrier(), order(dispatcher, customer()));
        dispatch(dispatcher, trip);
        var events = List.of(event("STOP_ARRIVED", stopIds(dispatcher, trip).get(0), null, 0, Map.of()));
        List<String> photos = List.of(photo());

        for (String role : List.of("ADMIN", "ACCOUNTANT", "DIRECTOR", "DRIVER")) {
            backfill(login(role), trip, "OUTSOURCED", null, photos, events)
                    .then()
                    .statusCode(403);
        }
    }

    private void dispatch(Session dispatcher, String trip) {
        as(dispatcher)
                .body(Map.of("version", tripVersion(dispatcher, trip)))
                .post("/api/v1/trips/" + trip + "/dispatch")
                .then()
                .statusCode(200);
    }

    private List<String> stopIds(Session dispatcher, String trip) {
        return as(dispatcher)
                .get("/api/v1/trips/" + trip)
                .then()
                .statusCode(200)
                .extract()
                .path("stops.id");
    }

    private String taskId(Session dispatcher, String trip, int stop) {
        return as(dispatcher)
                .get("/api/v1/trips/" + trip)
                .then()
                .statusCode(200)
                .extract()
                .path("stops[" + stop + "].tasks[0].id");
    }

    private String photo() {
        String key = "proofs/" + company() + "/2026/12/" + UUID.randomUUID() + ".jpg";
        storage.putObject(FileStorage.Bucket.PROOFS, key, JPEG_BYTES, "image/jpeg");
        return key;
    }

    /** Giờ sát hiện tại, cách nhau 1 ms để giữ thứ tự và không rơi vào tương lai. */
    private static Map<String, Object> event(
            String type, @Nullable String stopId, @Nullable String stopTaskId, int order, Map<String, Object> payload) {
        var body = new HashMap<String, Object>();
        body.put("eventId", UUID.randomUUID().toString());
        body.put("type", type);
        body.put("stopId", stopId);
        body.put("stopTaskId", stopTaskId);
        body.put("deviceTime", Instant.now().minusSeconds(1).plusMillis(order).toString());
        body.put("payload", payload);
        return body;
    }

    private Response backfill(
            Session session,
            String trip,
            @Nullable String reasonCode,
            @Nullable String note,
            List<String> photoKeys,
            List<Map<String, Object>> events) {
        var body = new HashMap<String, Object>();
        body.put("reasonCode", reasonCode);
        body.put("note", note);
        body.put("documentPhotoKeys", photoKeys);
        body.put("events", events);
        return as(session).body(body).post("/api/v1/trips/" + trip + "/backfill-events");
    }
}
