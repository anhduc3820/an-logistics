package vn.anlogistics.tms.execution.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.FieldViolation;

class BackfillPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final Map<String, Boolean> REASONS = Map.of("NO_PHONE", false, "OTHER", true);
    private static final List<String> PHOTOS = List.of("proofs/x.jpg");

    @Test
    void BR18_backfillRequiresReasonAndDocumentPhoto() {
        assertThat(codes(null, null, List.of(), "STOP_ARRIVED"))
                .containsExactlyInAnyOrder("REASON_REQUIRED", "DOCUMENT_PHOTO_REQUIRED");
        assertThat(codes("  ", null, PHOTOS, "STOP_ARRIVED")).containsExactly("REASON_REQUIRED");
        assertThat(codes("NOT_A_CODE", null, PHOTOS, "STOP_ARRIVED")).containsExactly("REASON_UNKNOWN");
        assertThat(codes("OTHER", " ", PHOTOS, "STOP_ARRIVED")).containsExactly("REASON_NOTE_REQUIRED");
    }

    @Test
    void BR18_allowsCompleteBackfill() {
        assertThat(codes("NO_PHONE", null, PHOTOS, "TRIP_STARTED")).isEmpty();
        assertThat(codes("OTHER", "Máy hỏng", PHOTOS, "TASK_COMPLETED")).isEmpty();
    }

    @Test
    void BR18_onlyTripMilestonesCanBeBackfilled() {
        for (var type : List.of("SOS_RAISED", "TRIP_ACCEPTED", "SHIFT_ENDED", "LOCATION_SAMPLES", "STOPS_REORDERED")) {
            assertThat(codes("NO_PHONE", null, PHOTOS, type)).containsExactly("EVENT_TYPE_NOT_ALLOWED");
        }
    }

    @Test
    void BR18_rejectsTimesInTheFuture() {
        var violations = BackfillPolicy.check(
                "NO_PHONE",
                null,
                REASONS,
                PHOTOS,
                List.of(new BackfillPolicy.Entry("STOP_ARRIVED", NOW.plusSeconds(60), null, null)),
                Set.of(),
                NOW);

        assertThat(violations).extracting(FieldViolation::code).containsExactly("EVENT_TIME_IN_FUTURE");
    }

    @Test
    void BR18_backfillRequiresHandledBy() {
        UUID stop = UUID.randomUUID();
        var done = entry("TASK_COMPLETED", stop, null);

        assertThat(violationsOf(Set.of(), done)).containsExactly("HANDLED_BY_REQUIRED");
        assertThat(violationsOf(Set.of(), done, entry("STOP_WORK_STARTED", stop, " ")))
                .containsExactly("HANDLED_BY_REQUIRED");
        assertThat(violationsOf(Set.of(), done, entry("STOP_WORK_STARTED", UUID.randomUUID(), "HIRED")))
                .containsExactly("HANDLED_BY_REQUIRED");
    }

    @Test
    void BR18_allowsHandledByFromBatchOrServerAndSkipsFailedStops() {
        UUID stop = UUID.randomUUID();
        var done = entry("TASK_COMPLETED", stop, null);

        assertThat(violationsOf(Set.of(), done, entry("STOP_WORK_STARTED", stop, "WAREHOUSE")))
                .isEmpty();
        assertThat(violationsOf(Set.of(stop), done)).isEmpty();
        assertThat(violationsOf(Set.of(), entry("TASK_FAILED", stop, null))).isEmpty();
    }

    private static BackfillPolicy.Entry entry(String type, UUID stopId, String handledBy) {
        return new BackfillPolicy.Entry(type, NOW.minusSeconds(60), stopId, handledBy);
    }

    private static List<String> violationsOf(Set<UUID> stopsWithHandledBy, BackfillPolicy.Entry... events) {
        return BackfillPolicy.check("NO_PHONE", null, REASONS, PHOTOS, List.of(events), stopsWithHandledBy, NOW)
                .stream()
                .map(FieldViolation::code)
                .toList();
    }

    private static List<String> codes(String reason, String note, List<String> photos, String type) {
        return BackfillPolicy.check(
                        reason,
                        note,
                        REASONS,
                        photos,
                        List.of(new BackfillPolicy.Entry(type, NOW.minusSeconds(60), null, null)),
                        Set.of(),
                        NOW)
                .stream()
                .map(FieldViolation::code)
                .toList();
    }
}
