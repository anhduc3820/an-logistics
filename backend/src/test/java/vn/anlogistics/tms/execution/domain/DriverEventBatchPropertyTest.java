package vn.anlogistics.tms.execution.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.jspecify.annotations.Nullable;

class DriverEventBatchPropertyTest {

    private static final Instant BASE = Instant.parse("2026-12-06T03:00:00Z");

    @Property(tries = 100)
    void BR15_randomDuplicatedAndShuffledBatchesNeverLoseOrDuplicateStoredEvents(
            @ForAll @Size(min = 1, max = 30) List<@IntRange(min = -3600, max = 3600) Integer> offsetsSec,
            @ForAll long shuffleSeed) {
        List<DriverEventBatchEngine.IncomingEvent> uniqueEvents = new ArrayList<>();
        Set<UUID> expectedIds = new HashSet<>();
        for (int i = 0; i < offsetsSec.size(); i++) {
            UUID id = new UUID(0x0193_0000_0000_7000L, i + 1L);
            expectedIds.add(id);
            uniqueEvents.add(new DriverEventBatchEngine.IncomingEvent(
                    id, "SHIFT_ENDED", null, null, null, BASE.plusSeconds(offsetsSec.get(i)), null, "1.0.0", Map.of()));
        }

        // Trộn ngẫu nhiên và chèn thêm bản sao để mô phỏng gửi lại khi mất mạng
        var rng = new Random(shuffleSeed);
        List<DriverEventBatchEngine.IncomingEvent> deliveryStream = new ArrayList<>(uniqueEvents);
        for (DriverEventBatchEngine.IncomingEvent ev : uniqueEvents) {
            if (rng.nextBoolean()) {
                deliveryStream.add(ev);
            }
        }
        Collections.shuffle(deliveryStream, rng);

        Map<UUID, DriverEventStoredResult> stored = new HashMap<>();
        var storePort = new DriverEventBatchEngine.EventStorePort() {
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
                return stored.putIfAbsent(event.eventId(), storedResult) == null;
            }
        };

        int appliedCount = 0;
        int duplicateCount = 0;
        for (DriverEventBatchEngine.IncomingEvent ev : DriverEventBatchEngine.sortByDeviceTime(deliveryStream)) {
            var outcome = DriverEventBatchEngine.processSingle(
                    ev, BASE, 10, true, true, storePort, (e, loc) -> DriverEventBatchEngine.HandlerDecision.applied());
            if (outcome.result() == DriverEventBatchResult.DUPLICATE) {
                duplicateCount++;
            } else {
                appliedCount++;
            }
        }

        assertThat(stored.keySet()).containsExactlyInAnyOrderElementsOf(expectedIds);
        assertThat(appliedCount).isEqualTo(uniqueEvents.size());
        assertThat(duplicateCount).isEqualTo(deliveryStream.size() - uniqueEvents.size());
    }
}
