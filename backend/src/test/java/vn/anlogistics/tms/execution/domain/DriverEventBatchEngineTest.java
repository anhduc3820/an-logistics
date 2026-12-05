package vn.anlogistics.tms.execution.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class DriverEventBatchEngineTest {

    private static final Instant SERVER_TIME = Instant.parse("2026-12-06T03:00:00Z");
    private static final EventLocation HCMC = new EventLocation(10.7769, 106.7009, 12);

    private static final class InMemoryStore implements DriverEventBatchEngine.EventStorePort {
        final Map<UUID, DriverEventStoredResult> stored = new HashMap<>();
        final Map<UUID, EventLocation> locations = new HashMap<>();

        @Override
        public boolean existsById(UUID eventId) {
            return stored.containsKey(eventId);
        }

        @Override
        public boolean insertIfAbsent(
                DriverEventBatchEngine.IncomingEvent event,
                DriverEventStoredResult storedResult,
                List<String> flags,
                @Nullable EventLocation acceptedLocation) {
            if (stored.putIfAbsent(event.eventId(), storedResult) != null) {
                return false;
            }
            if (acceptedLocation != null) {
                locations.put(event.eventId(), acceptedLocation);
            }
            return true;
        }
    }

    private static DriverEventBatchEngine.IncomingEvent sampleEvent(
            UUID id, Instant deviceTime, @Nullable EventLocation location) {
        return new DriverEventBatchEngine.IncomingEvent(
                id, "SHIFT_ENDED", null, null, null, deviceTime, location, "1.0.0", Map.of());
    }

    @Test
    void BR15_resendSameEventIdReturnsDuplicate() {
        var store = new InMemoryStore();
        UUID id = UUID.randomUUID();
        var event = sampleEvent(id, SERVER_TIME, HCMC);

        var first = DriverEventBatchEngine.processSingle(
                event,
                SERVER_TIME,
                10,
                true,
                true,
                store,
                (e, loc) -> DriverEventBatchEngine.HandlerDecision.applied());
        var second = DriverEventBatchEngine.processSingle(
                event,
                SERVER_TIME,
                10,
                true,
                true,
                store,
                (e, loc) -> DriverEventBatchEngine.HandlerDecision.applied());

        assertThat(first.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        assertThat(second.result()).isEqualTo(DriverEventBatchResult.DUPLICATE);
        assertThat(store.stored).hasSize(1);
    }

    @Test
    void BR15_rejectedEventCanBeResentAfterFix() {
        var store = new InMemoryStore();
        UUID id = UUID.randomUUID();
        var event = sampleEvent(id, SERVER_TIME, null);

        var rejected = DriverEventBatchEngine.processSingle(
                event,
                SERVER_TIME,
                10,
                true,
                true,
                store,
                (e, loc) -> DriverEventBatchEngine.HandlerDecision.rejected("MISSING_FIELD"));
        assertThat(rejected.result()).isEqualTo(DriverEventBatchResult.REJECTED);
        assertThat(rejected.rejectReason()).isEqualTo("MISSING_FIELD");
        assertThat(store.stored).isEmpty();

        var resent = DriverEventBatchEngine.processSingle(
                event,
                SERVER_TIME,
                10,
                true,
                true,
                store,
                (e, loc) -> DriverEventBatchEngine.HandlerDecision.applied());
        assertThat(resent.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        assertThat(store.stored).containsEntry(id, DriverEventStoredResult.APPLIED);
    }

    @Test
    void BR17_flagsClockSkew() {
        var store = new InMemoryStore();
        var skewedPast = sampleEvent(UUID.randomUUID(), SERVER_TIME.minusSeconds(11 * 60), null);
        var skewedFuture = sampleEvent(UUID.randomUUID(), SERVER_TIME.plusSeconds(15 * 60), null);

        var pastOutcome = DriverEventBatchEngine.processSingle(
                skewedPast,
                SERVER_TIME,
                10,
                true,
                true,
                store,
                (e, loc) -> DriverEventBatchEngine.HandlerDecision.applied());
        var futureOutcome = DriverEventBatchEngine.processSingle(
                skewedFuture,
                SERVER_TIME,
                10,
                true,
                true,
                store,
                (e, loc) -> DriverEventBatchEngine.HandlerDecision.conflict(List.of("trip_cancelled")));

        assertThat(pastOutcome.result()).isEqualTo(DriverEventBatchResult.APPLIED_WITH_FLAGS);
        assertThat(pastOutcome.flags()).containsExactly(ClockSkewPolicy.FLAG_CLOCK_SKEW);
        assertThat(futureOutcome.result()).isEqualTo(DriverEventBatchResult.CONFLICT);
        assertThat(futureOutcome.flags()).containsExactlyInAnyOrder("trip_cancelled", ClockSkewPolicy.FLAG_CLOCK_SKEW);
    }

    @Test
    void BR17_noFlagWithinThreshold() {
        var store = new InMemoryStore();
        var onBoundary = sampleEvent(UUID.randomUUID(), SERVER_TIME.minusSeconds(10 * 60), null);

        var outcome = DriverEventBatchEngine.processSingle(
                onBoundary,
                SERVER_TIME,
                10,
                true,
                true,
                store,
                (e, loc) -> DriverEventBatchEngine.HandlerDecision.applied());

        assertThat(outcome.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        assertThat(outcome.flags()).isEmpty();
    }

    @Test
    void BR28_dropsCoordinatesWithoutConsent() {
        var store = new InMemoryStore();
        UUID id = UUID.randomUUID();
        var event = sampleEvent(id, SERVER_TIME, HCMC);

        var outcome = DriverEventBatchEngine.processSingle(
                event,
                SERVER_TIME,
                10,
                true,
                false,
                store,
                (e, loc) -> DriverEventBatchEngine.HandlerDecision.applied());

        assertThat(outcome.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        assertThat(outcome.acceptedLocation()).isNull();
        assertThat(store.locations).doesNotContainKey(id);
    }

    @Test
    void BR28_dropsCoordinatesOutsideShift() {
        var store = new InMemoryStore();
        UUID id = UUID.randomUUID();
        var event = sampleEvent(id, SERVER_TIME, HCMC);

        var outcome = DriverEventBatchEngine.processSingle(
                event,
                SERVER_TIME,
                10,
                false,
                true,
                store,
                (e, loc) -> DriverEventBatchEngine.HandlerDecision.applied());

        assertThat(outcome.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        assertThat(outcome.acceptedLocation()).isNull();
        assertThat(store.locations).doesNotContainKey(id);
    }

    @Test
    void BR28_keepsCoordinatesInShiftWithConsent() {
        var store = new InMemoryStore();
        UUID id = UUID.randomUUID();
        var event = sampleEvent(id, SERVER_TIME, HCMC);

        var outcome = DriverEventBatchEngine.processSingle(
                event,
                SERVER_TIME,
                10,
                true,
                true,
                store,
                (e, loc) -> DriverEventBatchEngine.HandlerDecision.applied());

        assertThat(outcome.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        assertThat(outcome.acceptedLocation()).isEqualTo(HCMC);
        assertThat(store.locations).containsEntry(id, HCMC);
    }

    @Test
    void transientEventIsNotPersistedToDriverEvents() {
        var store = new InMemoryStore();
        var event = sampleEvent(UUID.randomUUID(), SERVER_TIME, null);

        var outcome = DriverEventBatchEngine.processSingle(
                event,
                SERVER_TIME,
                10,
                true,
                true,
                store,
                (e, loc) -> DriverEventBatchEngine.HandlerDecision.transientApplied(List.of()));

        assertThat(outcome.result()).isEqualTo(DriverEventBatchResult.APPLIED);
        assertThat(store.stored).isEmpty();
    }

    @Test
    void BR27_shiftPolicyRules() {
        Instant lastActivity = Instant.parse("2026-12-06T01:00:00Z");

        assertThat(ShiftPolicy.canCloseManually(false)).isTrue();
        assertThat(ShiftPolicy.canCloseManually(true)).isFalse();
        assertThat(ShiftPolicy.shouldAutoClose(lastActivity, Instant.parse("2026-12-06T03:00:00Z"), 2, false))
                .isTrue();
        assertThat(ShiftPolicy.shouldAutoClose(lastActivity, Instant.parse("2026-12-06T02:59:59Z"), 2, false))
                .isFalse();
        assertThat(ShiftPolicy.shouldAutoClose(lastActivity, Instant.parse("2026-12-06T05:00:00Z"), 2, true))
                .isFalse();
    }

    @Test
    void appVersionComparatorHandlesSemverAndEdgeCases() {
        assertThat(AppVersionComparator.isSupported(null, "1.2.0")).isTrue();
        assertThat(AppVersionComparator.isSupported("  ", "1.2.0")).isTrue();
        assertThat(AppVersionComparator.isSupported("1.2.0", "1.2.0")).isTrue();
        assertThat(AppVersionComparator.isSupported("v1.3.0-beta.1", "1.2.0")).isTrue();
        assertThat(AppVersionComparator.isSupported("2.0.0+build42", "1.9.9")).isTrue();
        assertThat(AppVersionComparator.isSupported("1.1.9", "1.2.0")).isFalse();
        assertThat(AppVersionComparator.isSupported("0.9.0", "1.0.0")).isFalse();
        assertThat(AppVersionComparator.isSupported("not-a-version", "1.0.0")).isFalse();
        assertThat(AppVersionComparator.isSupported("1.-1.0", "1.0.0")).isFalse();
        assertThat(AppVersionComparator.isSupported("1.2.3.4", "1.0.0")).isFalse();
    }

    @Test
    void eventLocationValidatesCoordinateBounds() {
        assertThat(new EventLocation(10.77, 106.70, 15).isValid()).isTrue();
        assertThat(new EventLocation(10.77, 106.70, null).isValid()).isTrue();
        assertThat(new EventLocation(91.0, 106.70, 10).isValid()).isFalse();
        assertThat(new EventLocation(10.77, -181.0, 10).isValid()).isFalse();
        assertThat(new EventLocation(10.77, 106.70, -5).isValid()).isFalse();
        assertThat(new EventLocation(Double.NaN, 106.70, 10).isValid()).isFalse();
        assertThat(DriverEventBatchResult.DUPLICATE.toStoredResult()).isEmpty();
        assertThat(DriverEventBatchResult.REJECTED.toStoredResult()).isEmpty();
        assertThat(DriverEventBatchResult.APPLIED_WITH_FLAGS.toStoredResult())
                .contains(DriverEventStoredResult.APPLIED_WITH_FLAGS);
        assertThat(DriverEventBatchResult.CONFLICT.toStoredResult()).contains(DriverEventStoredResult.CONFLICT);
    }
}
