package vn.anlogistics.tms.execution.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Đọc dễ dãi sự kiện điện thoại không gửi được (EP-004-T02, Đ-62). */
class UndeliveredEventTest {

    private static final UUID COMPANY = UUID.fromString("0193a6d0-0000-7000-8000-000000000001");
    private static final String ID = "0193a6d2-1a00-7c41-8a55-3e9d2f0b7a11";
    private static final String TRIP = "0193a6d2-1a00-7c41-8a55-3e9d2f0b7a12";
    private static final String STOP = "0193a6d2-1a00-7c41-8a55-3e9d2f0b7a13";
    private static final String TASK = "0193a6d2-1a00-7c41-8a55-3e9d2f0b7a14";

    @Test
    void TC102U1_mapsEveryKnownFieldAndDropsTheLocation() {
        var event = read(Map.of(
                "eventId",
                ID,
                "type",
                "TASK_COMPLETED",
                "tripId",
                TRIP,
                "stopId",
                STOP,
                "stopTaskId",
                TASK,
                "deviceTime",
                "2026-12-23T08:00:00+07:00",
                "appVersion",
                "1.2.0",
                "reasonCode",
                "PROOF_REQUIRED",
                "location",
                Map.of("lat", 10.5, "lon", 106.5),
                "payload",
                Map.of("note", "x", "items", List.of(Map.of("actualQty", 8)))));

        assertThat(event)
                .isEqualTo(new UndeliveredEvent(
                        ID,
                        UUID.fromString(ID),
                        "TASK_COMPLETED",
                        UUID.fromString(TRIP),
                        UUID.fromString(STOP),
                        UUID.fromString(TASK),
                        Instant.parse("2026-12-23T01:00:00Z"),
                        "1.2.0",
                        "PROOF_REQUIRED",
                        Map.of("note", "x", "items", List.of(Map.of("actualQty", 8)))));
    }

    @Test
    void TC102U1_BR28_coordinatesInsideThePayloadAreDroppedToo() {
        var event = read(Map.of(
                "eventId",
                ID,
                "payload",
                Map.of(
                        "location", Map.of("lat", 1),
                        "points", List.of(Map.of("lat", 10.5, "lon", 106.5, "recordedAt", "t")),
                        "deep", Map.of("Latitude", 1, "longitude", 2, "lng", 3, "kept", true))));

        assertThat(event.payload())
                .isEqualTo(Map.of("points", List.of(Map.of("recordedAt", "t")), "deep", Map.of("kept", true)));
    }

    @Test
    void TC102U2_onlyTheIdIsNeeded() {
        assertThat(read(Map.of("eventId", ID)))
                .isEqualTo(new UndeliveredEvent(
                        ID, UUID.fromString(ID), null, null, null, null, null, null, "UNSPECIFIED", Map.of()));
    }

    @Test
    void TC102U2_unusableValuesBecomeEmptyAndUnknownFieldsAreNotKept() {
        var raw = new HashMap<String, Object>();
        raw.put("eventId", ID);
        raw.put("type", " ");
        raw.put("tripId", "abc");
        raw.put("stopId", 5);
        raw.put("stopTaskId", null);
        raw.put("deviceTime", "yesterday");
        raw.put("reasonCode", "not a code\n");
        raw.put("gps", Map.of("a", 1));
        raw.put("payload", "text");

        var event = read(raw);

        assertThat(event)
                .isEqualTo(new UndeliveredEvent(
                        ID,
                        UUID.fromString(ID),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        "UNSPECIFIED",
                        Map.of("value", "text")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"+999999999-01-01T00:00:00Z", "0001-01-01T00:00:00Z"})
    void TC102U2_timeOutsideTheDatabaseRangeIsUnknown(String time) {
        assertThat(read(Map.of("eventId", ID, "deviceTime", time)).deviceTime()).isNull();
    }

    @Test
    void TC102U2_wrongIdGetsAStableIdPerCompanyAndIsAnsweredAsSent() {
        var first = read(Map.of("eventId", "ev-7"));
        var again = read(Map.of("eventId", "ev-7"));
        var otherCompany = UndeliveredEvent.read(Map.of("eventId", "ev-7"), UUID.randomUUID())
                .orElseThrow();

        assertThat(first.sentId()).isEqualTo("ev-7");
        assertThat(first.id()).isEqualTo(again.id()).isNotEqualTo(otherCompany.id());
        // UUID.fromString nhận cả dạng rút gọn; điện thoại không gửi dạng đó nên coi là văn bản
        assertThat(read(Map.of("eventId", "1-1-1-1-1")).id()).isNotEqualTo(UUID.fromString("1-1-1-1-1"));
        assertThat(read(Map.of("eventId", 7)).sentId()).isEqualTo("7");
    }

    @Test
    void TC102U2_nulCharacterAndBrokenSurrogatesAreRemoved() {
        var event = read(Map.of(
                "eventId",
                ID,
                "type",
                "A\u0000B",
                "payload",
                Map.of("no\u0000te", "x\u0000y", "list", List.of("\u0000", "\ud800"))));

        assertThat(event.type()).isEqualTo("AB");
        assertThat(event.payload()).isEqualTo(Map.of("note", "xy", "list", List.of("", "?")));
    }

    @Test
    void TC102U1_longTextsAreCut() {
        var event = read(Map.of("eventId", ID, "type", "T".repeat(500), "appVersion", "1".repeat(500)));

        assertThat(event.type()).hasSize(100);
        assertThat(event.appVersion()).hasSize(50);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"x"})
    void itemWithoutIdCannotBeConfirmed(String item) {
        assertThat(UndeliveredEvent.read(item, COMPANY)).isEmpty();
        assertThat(UndeliveredEvent.read(Map.of("type", "X"), COMPANY)).isEmpty();
        assertThat(UndeliveredEvent.read(Map.of("eventId", " "), COMPANY)).isEmpty();
    }

    private static UndeliveredEvent read(Map<String, ?> raw) {
        return UndeliveredEvent.read(raw, COMPANY).orElseThrow();
    }
}
