package vn.anlogistics.tms.execution.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.dispatch.domain.GeoDistance;
import vn.anlogistics.tms.dispatch.domain.HandledBy;
import vn.anlogistics.tms.dispatch.domain.StopMilestonePolicy;
import vn.anlogistics.tms.dispatch.domain.StopStatus;
import vn.anlogistics.tms.dispatch.domain.StopStatusCalculator;
import vn.anlogistics.tms.dispatch.domain.StopTaskStatus;
import vn.anlogistics.tms.dispatch.domain.TripStatus;

/**
 * Kiểm thử thuộc tính jqwik cho máy trạng thái điểm dừng và chuyến khi đồng bộ sự kiện tài xế (P11-T04; tab 9 § Chiến
 * lược kiểm thử, BR-11, BR-15, BR-16): chuỗi sự kiện ngẫu nhiên gửi đúng thứ tự, đảo thứ tự từng sự kiện, chia lô mất
 * một phần rồi gửi bù kèm bản sao đều không làm mất sự kiện hợp lệ và hội tụ về cùng một trạng thái cuối.
 */
class TripStopExecutionPropertyTest {

    private static final Instant T0 = Instant.parse("2026-12-09T01:00:00Z");

    @Property(tries = 300)
    void BR11_BR15_BR16_outOfOrderDuplicatedAndPartiallyDroppedBatchesConvergeToSameFinalState(
            @ForAll @IntRange(min = 2, max = 5) int stopCount,
            @ForAll @IntRange(min = 1, max = 3) int maxTasksPerStop,
            @ForAll long scenarioSeed,
            @ForAll long networkSeed) {
        var scenarioRng = new Random(scenarioSeed);
        var blueprint = buildScenario(stopCount, maxTasksPerStop, scenarioRng);

        // 1. Chạy chuẩn đúng thứ tự thời gian trong một lô duy nhất
        var referenceSim = new InMemoryTripExecution(blueprint);
        referenceSim.deliverBatch(blueprint.canonicalEvents());

        // 2. Mô phỏng mạng chập chờn: mất một nửa gói ở lần đầu, chia thành nhiều lô nhỏ đảo thứ tự và chèn bản sao,
        // sau đó bộ đồng bộ gửi lại toàn bộ những gì còn thiếu
        var netRng = new Random(networkSeed);
        var chaoticSim = new InMemoryTripExecution(blueprint);

        List<DriverEventBatchEngine.IncomingEvent> firstAttempt = new ArrayList<>();
        for (var ev : blueprint.canonicalEvents()) {
            if (netRng.nextBoolean()) {
                firstAttempt.add(ev);
            }
        }
        Collections.shuffle(firstAttempt, netRng);
        deliverInRandomSlices(chaoticSim, firstAttempt, netRng);

        List<DriverEventBatchEngine.IncomingEvent> retryStream = new ArrayList<>(blueprint.canonicalEvents());
        for (var ev : blueprint.canonicalEvents()) {
            if (netRng.nextBoolean()) {
                retryStream.add(ev);
            }
        }
        Collections.shuffle(retryStream, netRng);
        deliverInRandomSlices(chaoticSim, retryStream, netRng);

        assertThat(chaoticSim.rejectedCount).isZero();
        assertThat(chaoticSim.storedEvents.keySet())
                .containsExactlyInAnyOrderElementsOf(referenceSim.storedEvents.keySet());
        assertThat(chaoticSim.finalState()).isEqualTo(referenceSim.finalState());
    }

    @Property(tries = 200)
    void BR11_BR16_singleEventArbitraryPermutationConvergesIdentically(
            @ForAll @IntRange(min = 2, max = 4) int stopCount, @ForAll long scenarioSeed, @ForAll long permSeed) {
        var blueprint = buildScenario(stopCount, 2, new Random(scenarioSeed));

        var orderedSim = new InMemoryTripExecution(blueprint);
        orderedSim.deliverBatch(blueprint.canonicalEvents());

        // Gửi từng sự kiện rời rạc theo thứ tự hoán vị hoàn toàn ngẫu nhiên (trường hợp xấu nhất của đảo thứ tự)
        List<DriverEventBatchEngine.IncomingEvent> permuted = new ArrayList<>(blueprint.canonicalEvents());
        Collections.shuffle(permuted, new Random(permSeed));

        var permutedSim = new InMemoryTripExecution(blueprint);
        for (var single : permuted) {
            permutedSim.deliverBatch(List.of(single));
        }

        assertThat(permutedSim.rejectedCount).isZero();
        assertThat(permutedSim.storedEvents).hasSameSizeAs(blueprint.canonicalEvents());
        assertThat(permutedSim.finalState()).isEqualTo(orderedSim.finalState());
    }

    @Property(tries = 200)
    void BR16_dispatcherChangeBetweenDriverEventsNeverLosesEventsNorOverwritesTheDecision(
            @ForAll @IntRange(min = 2, max = 4) int stopCount,
            @ForAll long scenarioSeed,
            @ForAll @IntRange(min = 0, max = 100) int cutPercent) {
        var rng = new Random(scenarioSeed);
        var blueprint = buildScenario(stopCount, 2, rng);
        var victim = blueprint.stops().get(rng.nextInt(stopCount)).stopId();
        int cut = blueprint.canonicalEvents().size() * cutPercent / 100;

        var sim = new InMemoryTripExecution(blueprint);
        Set<UUID> cancelledByDispatcher = Set.of();
        for (int i = 0; i < blueprint.canonicalEvents().size(); i++) {
            if (i == cut) {
                cancelledByDispatcher = sim.cancelByDispatcher(victim);
            }
            sim.deliverBatch(List.of(blueprint.canonicalEvents().get(i)));
        }
        if (cut >= blueprint.canonicalEvents().size()) {
            cancelledByDispatcher = sim.cancelByDispatcher(victim);
        }

        // không mất sự kiện nào (kể cả sự kiện xung đột), và quyết định của điều phối không bị tài xế ghi đè
        assertThat(sim.rejectedCount).isZero();
        assertThat(sim.storedEvents).hasSameSizeAs(blueprint.canonicalEvents());
        for (UUID taskId : cancelledByDispatcher) {
            assertThat(sim.finalState().tasks().get(taskId).status()).isEqualTo(StopTaskStatus.CANCELLED);
        }
    }

    private static void deliverInRandomSlices(
            InMemoryTripExecution sim, List<DriverEventBatchEngine.IncomingEvent> stream, Random rng) {
        int idx = 0;
        while (idx < stream.size()) {
            int sliceLen = 1 + rng.nextInt(Math.min(5, stream.size() - idx));
            sim.deliverBatch(stream.subList(idx, idx + sliceLen));
            idx += sliceLen;
        }
    }

    private record StopBlueprint(UUID stopId, int seq, double lat, double lon, List<UUID> taskIds) {}

    private record ScenarioBlueprint(
            UUID tripId, List<StopBlueprint> stops, List<DriverEventBatchEngine.IncomingEvent> canonicalEvents) {}

    private static ScenarioBlueprint buildScenario(int stopCount, int maxTasksPerStop, Random rng) {
        UUID tripId = new UUID(0x0193_AAAA_0000_7000L, 1L);
        List<StopBlueprint> stops = new ArrayList<>(stopCount);
        long idSeq = 10L;
        for (int i = 0; i < stopCount; i++) {
            UUID stopId = new UUID(0x0193_BBBB_0000_7000L, ++idSeq);
            int taskCount = 1 + rng.nextInt(maxTasksPerStop);
            List<UUID> tasks = new ArrayList<>(taskCount);
            for (int t = 0; t < taskCount; t++) {
                tasks.add(new UUID(0x0193_CCCC_0000_7000L, ++idSeq));
            }
            stops.add(new StopBlueprint(stopId, i + 1, 10.75 + i * 0.01, 106.65 + i * 0.01, tasks));
        }

        List<DriverEventBatchEngine.IncomingEvent> events = new ArrayList<>();
        long clockSec = 0L;
        long eventCounter = 100L;

        // TRIP_STARTED trên chuyến đã ACCEPTED
        events.add(new DriverEventBatchEngine.IncomingEvent(
                new UUID(0x0193_EEEE_0000_7000L, ++eventCounter),
                "TRIP_STARTED",
                tripId,
                null,
                null,
                T0.plusSeconds(clockSec += 10),
                new EventLocation(10.75, 106.65, 10),
                "1.0.0",
                Map.of("odometerKm", "10500.0", "odometerPhotoKey", "proofs/odo.jpg")));

        for (StopBlueprint stop : stops) {
            int mode = rng.nextInt(3); // 0: làm bình thường; 1: bỏ qua rồi quay lại làm; 2: bỏ qua hẳn
            if (mode == 1 || mode == 2) {
                events.add(new DriverEventBatchEngine.IncomingEvent(
                        new UUID(0x0193_EEEE_0000_7000L, ++eventCounter),
                        "STOP_SKIPPED",
                        tripId,
                        stop.stopId(),
                        null,
                        T0.plusSeconds(clockSec += 15),
                        null,
                        "1.0.0",
                        Map.of("reasonCode", "GATE_CLOSED")));
            }
            if (mode == 2) {
                continue;
            }
            boolean insideGeofence = rng.nextBoolean();
            double evLat = insideGeofence ? stop.lat() : stop.lat() + 0.01;
            events.add(new DriverEventBatchEngine.IncomingEvent(
                    new UUID(0x0193_EEEE_0000_7000L, ++eventCounter),
                    "STOP_ARRIVED",
                    tripId,
                    stop.stopId(),
                    null,
                    T0.plusSeconds(clockSec += 20),
                    new EventLocation(evLat, stop.lon(), 12),
                    "1.0.0",
                    Map.of()));

            HandledBy handledBy = HandledBy.values()[rng.nextInt(HandledBy.values().length)];
            events.add(new DriverEventBatchEngine.IncomingEvent(
                    new UUID(0x0193_EEEE_0000_7000L, ++eventCounter),
                    "STOP_WORK_STARTED",
                    tripId,
                    stop.stopId(),
                    null,
                    T0.plusSeconds(clockSec += 15),
                    null,
                    "1.0.0",
                    Map.of("handledBy", handledBy.name())));

            for (UUID taskId : stop.taskIds()) {
                events.add(new DriverEventBatchEngine.IncomingEvent(
                        new UUID(0x0193_EEEE_0000_7000L, ++eventCounter),
                        "TASK_COMPLETED",
                        tripId,
                        stop.stopId(),
                        taskId,
                        T0.plusSeconds(clockSec += 15),
                        null,
                        "1.0.0",
                        Map.of("recipientName", "Người nhận", "photoKeys", List.of("proofs/p1.jpg"))));
            }

            events.add(new DriverEventBatchEngine.IncomingEvent(
                    new UUID(0x0193_EEEE_0000_7000L, ++eventCounter),
                    "STOP_DEPARTED",
                    tripId,
                    stop.stopId(),
                    null,
                    T0.plusSeconds(clockSec += 15),
                    null,
                    "1.0.0",
                    Map.of()));
        }

        return new ScenarioBlueprint(tripId, stops, events);
    }

    private record ConvergedTaskState(
            StopTaskStatus status, @Nullable Instant completedAt) {}

    private record ConvergedTripState(
            TripStatus tripStatus,
            @Nullable Instant startedAt,
            @Nullable BigDecimal odometerStartKm,
            Map<UUID, StopMilestonePolicy.StopSnapshot> stops,
            Map<UUID, ConvergedTaskState> tasks) {}

    private static final class InMemoryTripExecution {
        private TripStatus tripStatus = TripStatus.ACCEPTED;
        private @Nullable Instant startedAt;
        private @Nullable BigDecimal odometerStartKm;
        private final Map<UUID, StopBlueprint> stopBlueprints = new LinkedHashMap<>();
        private final Map<UUID, StopMilestonePolicy.StopSnapshot> stopSnapshots = new LinkedHashMap<>();
        private final Map<UUID, ConvergedTaskState> taskStates = new LinkedHashMap<>();
        private final Map<UUID, DriverEventStoredResult> storedEvents = new HashMap<>();
        private int rejectedCount = 0;

        InMemoryTripExecution(ScenarioBlueprint blueprint) {
            for (var s : blueprint.stops()) {
                stopBlueprints.put(s.stopId(), s);
                stopSnapshots.put(s.stopId(), StopMilestonePolicy.StopSnapshot.initial(StopStatus.PENDING));
                for (UUID taskId : s.taskIds()) {
                    taskStates.put(taskId, new ConvergedTaskState(StopTaskStatus.PENDING, null));
                }
            }
        }

        void deliverBatch(List<DriverEventBatchEngine.IncomingEvent> batch) {
            var storePort = new DriverEventBatchEngine.EventStorePort() {
                @Override
                public boolean existsById(UUID eventId) {
                    return storedEvents.containsKey(eventId);
                }

                @Override
                public boolean insertIfAbsent(
                        DriverEventBatchEngine.IncomingEvent event,
                        DriverEventStoredResult storedResult,
                        List<String> flags,
                        @Nullable EventLocation acceptedLocation) {
                    return storedEvents.putIfAbsent(event.eventId(), storedResult) == null;
                }
            };

            for (var ev : DriverEventBatchEngine.sortByDeviceTime(batch)) {
                var outcome = DriverEventBatchEngine.processSingle(
                        ev, T0.plusSeconds(600), 60, true, true, storePort, this::applyEvent);
                if (outcome.result() == DriverEventBatchResult.REJECTED) {
                    rejectedCount++;
                }
            }
        }

        private DriverEventBatchEngine.HandlerDecision applyEvent(
                DriverEventBatchEngine.IncomingEvent ev, @Nullable EventLocation loc) {
            Instant at = ev.deviceTime();
            return switch (ev.type()) {
                case "TRIP_STARTED" -> {
                    var d = StopMilestonePolicy.decideStart(tripStatus, true);
                    if (d instanceof StopMilestonePolicy.StartDecision.Apply apply) {
                        tripStatus = TripStatus.IN_PROGRESS;
                        startedAt = startedAt != null ? startedAt : at;
                        odometerStartKm =
                                new BigDecimal(ev.payload().get("odometerKm").toString());
                        promoteEnRoute();
                        yield apply.outOfOrder()
                                ? DriverEventBatchEngine.HandlerDecision.appliedWithFlags(List.of("out_of_order"))
                                : DriverEventBatchEngine.HandlerDecision.applied();
                    }
                    yield DriverEventBatchEngine.HandlerDecision.conflict(List.of());
                }
                case "STOP_ARRIVED" -> {
                    UUID stopId = Objects.requireNonNull(ev.stopId());
                    var bp = stopBlueprints.get(stopId);
                    boolean mismatch = GeoDistance.isGeofenceMismatch(
                            bp.lat(),
                            bp.lon(),
                            200,
                            200,
                            loc != null ? loc.lat() : null,
                            loc != null ? loc.lon() : null);
                    var d = StopMilestonePolicy.onArrive(tripStatus, true, stopSnapshots.get(stopId), at, mismatch);
                    yield finishStopDecision(stopId, d, mismatch, false);
                }
                case "STOP_WORK_STARTED" -> {
                    UUID stopId = Objects.requireNonNull(ev.stopId());
                    HandledBy hb = Objects.requireNonNull(
                            HandledBy.parse((String) ev.payload().get("handledBy")));
                    var d = StopMilestonePolicy.onWorkStart(tripStatus, true, stopSnapshots.get(stopId), hb, at);
                    yield finishStopDecision(stopId, d, false, false);
                }
                case "TASK_COMPLETED" -> {
                    UUID stopId = Objects.requireNonNull(ev.stopId());
                    UUID taskId = Objects.requireNonNull(ev.stopTaskId());
                    var curTask = taskStates.get(taskId);
                    if (curTask.status() != StopTaskStatus.PENDING) {
                        yield DriverEventBatchEngine.HandlerDecision.conflict(List.of());
                    }
                    var stopSnap = stopSnapshots.get(stopId);
                    boolean outOfOrder =
                            tripStatus != TripStatus.IN_PROGRESS || stopSnap.status() != StopStatus.IN_SERVICE;
                    taskStates.put(taskId, new ConvergedTaskState(StopTaskStatus.DONE, at));

                    var bp = stopBlueprints.get(stopId);
                    List<StopTaskStatus> statuses = bp.taskIds().stream()
                            .map(id -> taskStates.get(id).status())
                            .toList();
                    StopStatus baseStatus = StopMilestonePolicy.isTerminalWorkStatus(stopSnap.status())
                            ? stopSnap.status()
                            : StopStatus.IN_SERVICE;
                    StopStatus nextStatus = StopStatusCalculator.compute(baseStatus, statuses);
                    Instant latestDone = bp.taskIds().stream()
                            .map(id -> taskStates.get(id).completedAt())
                            .filter(Objects::nonNull)
                            .max(Comparator.naturalOrder())
                            .orElse(at);
                    Instant nextDoneAt = StopMilestonePolicy.isTerminalWorkStatus(nextStatus) ? latestDone : null;
                    var updated = stopSnap.withStatusAndDoneAt(nextStatus, nextDoneAt);
                    stopSnapshots.put(stopId, updated);
                    if (updated.departedAt() != null && StopMilestonePolicy.isTerminalWorkStatus(nextStatus)) {
                        promoteEnRoute();
                    }
                    yield outOfOrder
                            ? DriverEventBatchEngine.HandlerDecision.appliedWithFlags(List.of("out_of_order"))
                            : DriverEventBatchEngine.HandlerDecision.applied();
                }
                case "STOP_DEPARTED" -> {
                    UUID stopId = Objects.requireNonNull(ev.stopId());
                    var d = StopMilestonePolicy.onDepart(tripStatus, true, stopSnapshots.get(stopId), at);
                    yield finishStopDecision(stopId, d, false, true);
                }
                case "STOP_SKIPPED" -> {
                    UUID stopId = Objects.requireNonNull(ev.stopId());
                    String reason = (String) ev.payload().get("reasonCode");
                    var d = StopMilestonePolicy.onSkip(tripStatus, true, stopSnapshots.get(stopId), reason, at);
                    yield finishStopDecision(stopId, d, false, true);
                }
                default -> DriverEventBatchEngine.HandlerDecision.rejected("UNSUPPORTED");
            };
        }

        private DriverEventBatchEngine.HandlerDecision finishStopDecision(
                UUID stopId,
                StopMilestonePolicy.MilestoneDecision decision,
                boolean geofenceMismatch,
                boolean checkEnRoute) {
            if (decision instanceof StopMilestonePolicy.MilestoneDecision.Apply apply) {
                stopSnapshots.put(stopId, apply.updated());
                if (checkEnRoute) {
                    promoteEnRoute();
                }
                List<String> flags = new ArrayList<>(2);
                if (geofenceMismatch) {
                    flags.add("geofence_mismatch");
                }
                if (apply.outOfOrder()) {
                    flags.add("out_of_order");
                }
                return flags.isEmpty()
                        ? DriverEventBatchEngine.HandlerDecision.applied()
                        : DriverEventBatchEngine.HandlerDecision.appliedWithFlags(flags);
            }
            return DriverEventBatchEngine.HandlerDecision.conflict(List.of());
        }

        private void promoteEnRoute() {
            List<StopMilestonePolicy.OrderedStop> ordered = stopBlueprints.values().stream()
                    .map(bp -> {
                        var snap = stopSnapshots.get(bp.stopId());
                        return new StopMilestonePolicy.OrderedStop(
                                bp.stopId(), bp.seq(), null, snap.status(), snap.arrivedAt(), snap.departedAt());
                    })
                    .toList();
            StopMilestonePolicy.nextEnRouteStopId(tripStatus, ordered).ifPresent(nextId -> {
                var s = stopSnapshots.get(nextId);
                stopSnapshots.put(
                        nextId,
                        new StopMilestonePolicy.StopSnapshot(
                                StopStatus.EN_ROUTE,
                                s.arrivedAt(),
                                s.workStartedAt(),
                                s.doneAt(),
                                s.departedAt(),
                                s.handledBy(),
                                s.geofenceMismatch(),
                                s.skipReasonCode()));
            });
        }

        /** Điều phối huỷ các việc còn chờ của điểm; trả về mã các việc bị huỷ. */
        Set<UUID> cancelByDispatcher(UUID stopId) {
            var bp = stopBlueprints.get(stopId);
            Set<UUID> cancelled = new java.util.HashSet<>();
            for (UUID taskId : bp.taskIds()) {
                if (taskStates.get(taskId).status() == StopTaskStatus.PENDING) {
                    taskStates.put(taskId, new ConvergedTaskState(StopTaskStatus.CANCELLED, null));
                    cancelled.add(taskId);
                }
            }
            List<StopTaskStatus> statuses =
                    bp.taskIds().stream().map(id -> taskStates.get(id).status()).toList();
            var snap = stopSnapshots.get(stopId);
            var next = StopStatusCalculator.compute(snap.status(), statuses);
            stopSnapshots.put(stopId, snap.withStatusAndDoneAt(next, snap.doneAt()));
            return cancelled;
        }

        ConvergedTripState finalState() {
            return new ConvergedTripState(
                    tripStatus, startedAt, odometerStartKm, Map.copyOf(stopSnapshots), Map.copyOf(taskStates));
        }
    }
}
