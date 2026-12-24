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
import vn.anlogistics.tms.dispatch.domain.DriverActionPolicy;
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
 *
 * <p>P13-T06: bộ sinh phủ mọi loại sự kiện ở tab 5 trừ {@code LOCATION_SAMPLES}. Đảo thứ tự giữ đúng các cặp mà thứ
 * tự đổi kết quả (xem {@link #keepingPreconditions}); ứng dụng bảo đảm các cặp này bằng cách gửi theo
 * {@code deviceTime}.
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
        deliverInRandomSlices(chaoticSim, keepingPreconditions(firstAttempt, blueprint), netRng);

        List<DriverEventBatchEngine.IncomingEvent> retryStream = new ArrayList<>(blueprint.canonicalEvents());
        for (var ev : blueprint.canonicalEvents()) {
            if (netRng.nextBoolean()) {
                retryStream.add(ev);
            }
        }
        Collections.shuffle(retryStream, netRng);
        deliverInRandomSlices(chaoticSim, keepingPreconditions(retryStream, blueprint), netRng);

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
        for (var single : keepingPreconditions(permuted, blueprint)) {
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

    @Property(tries = 100)
    void BR14_tripCompletedBeforeStopsAreFinishedIsKeptAsConflictAndChangesNothing(@ForAll long scenarioSeed) {
        var blueprint = buildScenario(3, 2, new Random(scenarioSeed));
        var sim = new InMemoryTripExecution(blueprint);
        sim.deliverBatch(head(blueprint));
        var before = sim.finalState();
        var completion = blueprint.canonicalEvents().stream()
                .filter(e -> e.type().equals("TRIP_COMPLETED"))
                .findFirst()
                .orElseThrow();

        sim.deliverBatch(List.of(completion));

        assertThat(sim.rejectedCount).isZero();
        assertThat(sim.storedEvents).containsEntry(completion.eventId(), DriverEventStoredResult.CONFLICT);
        assertThat(sim.finalState()).isEqualTo(before);
    }

    /** Mở chuyến: các sự kiện tới hết {@code TRIP_STARTED}. */
    private static List<DriverEventBatchEngine.IncomingEvent> head(ScenarioBlueprint blueprint) {
        var events = blueprint.canonicalEvents();
        int started = 0;
        while (!events.get(started).type().equals("TRIP_STARTED")) {
            started++;
        }
        return events.subList(0, started + 1);
    }

    /**
     * Giữ các cặp mà thứ tự đổi kết quả: nhận chuyến trước mọi thao tác; bắt đầu chuyến (mở ca) trước đổi thứ tự, sự
     * cố, SOS; ngoại lệ lần hai sau lần đầu; kết thúc chuyến và kết ca sau cùng.
     */
    private static List<DriverEventBatchEngine.IncomingEvent> keepingPreconditions(
            List<DriverEventBatchEngine.IncomingEvent> stream, ScenarioBlueprint blueprint) {
        List<DriverEventBatchEngine.IncomingEvent> opening = new ArrayList<>();
        List<DriverEventBatchEngine.IncomingEvent> middle = new ArrayList<>();
        List<DriverEventBatchEngine.IncomingEvent> secondIssues = new ArrayList<>();
        List<DriverEventBatchEngine.IncomingEvent> closing = new ArrayList<>();
        var accepted = head(blueprint).stream()
                .filter(e -> e.type().equals("TRIP_ACCEPTED"))
                .findFirst()
                .orElseThrow();
        var started = head(blueprint).get(head(blueprint).size() - 1);
        opening.add(accepted);
        opening.add(started);
        for (var ev : stream) {
            if (ev.type().equals("TRIP_COMPLETED") || ev.type().equals("SHIFT_ENDED")) {
                closing.add(ev);
            } else if (ev.payload().containsKey("second")) {
                secondIssues.add(ev);
            } else {
                middle.add(ev);
            }
        }
        closing.sort(Comparator.comparing(DriverEventBatchEngine.IncomingEvent::deviceTime));
        List<DriverEventBatchEngine.IncomingEvent> ordered = new ArrayList<>(opening);
        ordered.addAll(middle);
        // lần hai chỉ giữ nguyên nghĩa khi lần đầu đã tới
        for (var second : secondIssues) {
            boolean firstDelivered = middle.stream()
                    .anyMatch(e -> e.type().equals("TASK_ISSUE_REPORTED")
                            && Objects.equals(e.stopTaskId(), second.stopTaskId()));
            if (firstDelivered) {
                ordered.add(second);
            }
        }
        // kết thúc chuyến và kết ca chỉ tới khi mọi sự kiện trước đó đã tới
        if (stream.stream()
                        .map(DriverEventBatchEngine.IncomingEvent::eventId)
                        .distinct()
                        .count()
                == blueprint.canonicalEvents().size()) {
            ordered.addAll(closing);
        }
        return ordered;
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

        for (String type : List.of("TRIP_SEEN", "TRIP_ACCEPTED", "CHANGE_ACKNOWLEDGED")) {
            events.add(event(++eventCounter, type, tripId, null, null, T0.plusSeconds(clockSec += 5), Map.of()));
        }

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

        if (rng.nextBoolean()) {
            List<String> order = new ArrayList<>(
                    stops.stream().map(s -> s.stopId().toString()).toList());
            Collections.shuffle(order, rng);
            events.add(event(
                    ++eventCounter,
                    "STOPS_REORDERED",
                    tripId,
                    null,
                    null,
                    T0.plusSeconds(clockSec += 5),
                    Map.of("stopIds", order, "reasonCode", "TRAFFIC")));
        }

        for (StopBlueprint stop : stops) {
            if (rng.nextInt(4) == 0) {
                String type = rng.nextBoolean() ? "SOS_RAISED" : "INCIDENT_REPORTED";
                events.add(event(++eventCounter, type, tripId, null, null, T0.plusSeconds(clockSec += 5), Map.of()));
            }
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
                String type = List.of("TASK_COMPLETED", "TASK_ISSUE_REPORTED", "TASK_FAILED")
                        .get(rng.nextInt(3));
                events.add(event(
                        ++eventCounter,
                        type,
                        tripId,
                        stop.stopId(),
                        taskId,
                        T0.plusSeconds(clockSec += 15),
                        Map.of("photoKeys", List.of("proofs/p1.jpg"))));
                if (type.equals("TASK_ISSUE_REPORTED") && rng.nextBoolean()) {
                    events.add(event(
                            ++eventCounter,
                            type,
                            tripId,
                            stop.stopId(),
                            taskId,
                            T0.plusSeconds(clockSec += 5),
                            Map.of("second", true)));
                }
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

        events.add(event(
                ++eventCounter,
                "TRIP_COMPLETED",
                tripId,
                null,
                null,
                T0.plusSeconds(clockSec += 15),
                Map.of("odometerKm", "10620.5")));
        events.add(event(++eventCounter, "SHIFT_ENDED", null, null, null, T0.plusSeconds(clockSec + 15), Map.of()));

        return new ScenarioBlueprint(tripId, stops, events);
    }

    private static DriverEventBatchEngine.IncomingEvent event(
            long counter,
            String type,
            @Nullable UUID tripId,
            @Nullable UUID stopId,
            @Nullable UUID taskId,
            Instant at,
            Map<String, Object> payload) {
        return new DriverEventBatchEngine.IncomingEvent(
                new UUID(0x0193_EEEE_0000_7000L, counter), type, tripId, stopId, taskId, at, null, "1.0.0", payload);
    }

    private record ConvergedTaskState(
            StopTaskStatus status, @Nullable Instant completedAt) {}

    private record ConvergedTripState(
            TripStatus tripStatus,
            @Nullable Instant startedAt,
            @Nullable BigDecimal odometerStartKm,
            Map<UUID, StopMilestonePolicy.StopSnapshot> stops,
            Map<UUID, ConvergedTaskState> tasks,
            Map<UUID, Integer> actualSeq,
            @Nullable BigDecimal odometerEndKm,
            boolean shiftOpen,
            Set<UUID> incidents) {}

    private static final class InMemoryTripExecution {
        private TripStatus tripStatus = TripStatus.DISPATCHED;
        private @Nullable BigDecimal odometerEndKm;
        private boolean shiftOpen;
        private final Set<UUID> incidents = new java.util.HashSet<>();
        private final Map<UUID, Integer> actualSeq = new HashMap<>();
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
                        shiftOpen = true;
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
                case "TRIP_SEEN" -> driverAction(DriverActionPolicy.Action.SEE);
                case "CHANGE_ACKNOWLEDGED" -> driverAction(DriverActionPolicy.Action.ACKNOWLEDGE);
                case "TRIP_ACCEPTED" -> {
                    var decision = driverAction(DriverActionPolicy.Action.ACCEPT);
                    if (tripStatus == TripStatus.DISPATCHED) {
                        tripStatus = TripStatus.ACCEPTED;
                    }
                    yield decision;
                }
                case "TASK_COMPLETED" -> closeTask(ev, StopTaskStatus.DONE);
                case "TASK_ISSUE_REPORTED" -> closeTask(ev, StopTaskStatus.DONE_WITH_ISSUES);
                case "TASK_FAILED" -> closeTask(ev, StopTaskStatus.FAILED);
                case "STOPS_REORDERED" -> {
                    var requested = ((List<?>)
                                    Objects.requireNonNull(ev.payload().get("stopIds")))
                            .stream().map(id -> UUID.fromString(id.toString())).toList();
                    var d = StopMilestonePolicy.decideReorder(tripStatus, true, orderedStops(), requested);
                    if (!(d instanceof StopMilestonePolicy.ReorderDecision.Apply apply)) {
                        yield DriverEventBatchEngine.HandlerDecision.conflict(List.of());
                    }
                    for (int i = 0; i < apply.orderedActiveStopIds().size(); i++) {
                        actualSeq.put(apply.orderedActiveStopIds().get(i), i + 1);
                    }
                    stopSnapshots.replaceAll(
                            (id, snap) -> snap.status() == StopStatus.EN_ROUTE && snap.arrivedAt() == null
                                    ? withStatus(snap, StopStatus.PENDING)
                                    : snap);
                    promoteEnRoute();
                    yield DriverEventBatchEngine.HandlerDecision.applied();
                }
                case "INCIDENT_REPORTED", "SOS_RAISED" -> {
                    boolean sos = ev.type().equals("SOS_RAISED");
                    if (!shiftOpen && !sos) {
                        yield DriverEventBatchEngine.HandlerDecision.rejected("SHIFT_REQUIRED");
                    }
                    incidents.add(ev.eventId());
                    yield shiftOpen
                            ? DriverEventBatchEngine.HandlerDecision.applied()
                            : DriverEventBatchEngine.HandlerDecision.appliedWithFlags(List.of("outside_shift"));
                }
                case "TRIP_COMPLETED" -> {
                    var statuses = stopSnapshots.values().stream()
                            .map(StopMilestonePolicy.StopSnapshot::status)
                            .toList();
                    if (!StopMilestonePolicy.canComplete(tripStatus, true, statuses)) {
                        yield DriverEventBatchEngine.HandlerDecision.conflict(List.of());
                    }
                    tripStatus = TripStatus.COMPLETED;
                    odometerEndKm =
                            new BigDecimal(Objects.requireNonNull(ev.payload().get("odometerKm"))
                                    .toString());
                    yield DriverEventBatchEngine.HandlerDecision.applied();
                }
                case "SHIFT_ENDED" -> {
                    if (tripStatus == TripStatus.IN_PROGRESS) {
                        yield DriverEventBatchEngine.HandlerDecision.rejected("SHIFT_HAS_TRIP_IN_PROGRESS");
                    }
                    shiftOpen = false;
                    yield DriverEventBatchEngine.HandlerDecision.applied();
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

        private DriverEventBatchEngine.HandlerDecision driverAction(DriverActionPolicy.Action action) {
            return DriverActionPolicy.decide(action, tripStatus, true) == DriverActionPolicy.Outcome.CONFLICT
                    ? DriverEventBatchEngine.HandlerDecision.conflict(List.of())
                    : DriverEventBatchEngine.HandlerDecision.applied();
        }

        /** Cùng quy tắc với {@code DriverStopActions.completeTask} và {@code closeTaskWithResult}. */
        private DriverEventBatchEngine.HandlerDecision closeTask(
                DriverEventBatchEngine.IncomingEvent ev, StopTaskStatus result) {
            UUID stopId = Objects.requireNonNull(ev.stopId());
            UUID taskId = Objects.requireNonNull(ev.stopTaskId());
            var stopSnap = stopSnapshots.get(stopId);
            var curTask = taskStates.get(taskId);
            if ((tripStatus != TripStatus.IN_PROGRESS && tripStatus != TripStatus.ACCEPTED)
                    || stopSnap.status() == StopStatus.CANCELLED) {
                return DriverEventBatchEngine.HandlerDecision.conflict(List.of());
            }
            if (result == StopTaskStatus.DONE_WITH_ISSUES
                    && curTask.status() == StopTaskStatus.DONE_WITH_ISSUES
                    && stopSnap.departedAt() == null) {
                return DriverEventBatchEngine.HandlerDecision.applied();
            }
            if (curTask.status() != StopTaskStatus.PENDING) {
                return DriverEventBatchEngine.HandlerDecision.conflict(List.of());
            }
            Instant at = ev.deviceTime();
            taskStates.put(taskId, new ConvergedTaskState(result, at));

            var bp = stopBlueprints.get(stopId);
            List<StopTaskStatus> statuses =
                    bp.taskIds().stream().map(id -> taskStates.get(id).status()).toList();
            boolean keepStatus = StopMilestonePolicy.isTerminalWorkStatus(stopSnap.status())
                    || (result == StopTaskStatus.FAILED && stopSnap.status() == StopStatus.ARRIVED);
            StopStatus nextStatus =
                    StopStatusCalculator.compute(keepStatus ? stopSnap.status() : StopStatus.IN_SERVICE, statuses);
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
            return DriverEventBatchEngine.HandlerDecision.applied();
        }

        private List<StopMilestonePolicy.OrderedStop> orderedStops() {
            return stopBlueprints.values().stream()
                    .map(bp -> {
                        var snap = stopSnapshots.get(bp.stopId());
                        return new StopMilestonePolicy.OrderedStop(
                                bp.stopId(),
                                bp.seq(),
                                actualSeq.get(bp.stopId()),
                                snap.status(),
                                snap.arrivedAt(),
                                snap.departedAt());
                    })
                    .toList();
        }

        private static StopMilestonePolicy.StopSnapshot withStatus(
                StopMilestonePolicy.StopSnapshot s, StopStatus status) {
            return new StopMilestonePolicy.StopSnapshot(
                    status,
                    s.arrivedAt(),
                    s.workStartedAt(),
                    s.doneAt(),
                    s.departedAt(),
                    s.handledBy(),
                    s.geofenceMismatch(),
                    s.skipReasonCode());
        }

        private void promoteEnRoute() {
            StopMilestonePolicy.nextEnRouteStopId(tripStatus, orderedStops())
                    .ifPresent(nextId ->
                            stopSnapshots.put(nextId, withStatus(stopSnapshots.get(nextId), StopStatus.EN_ROUTE)));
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
                    tripStatus,
                    startedAt,
                    odometerStartKm,
                    Map.copyOf(stopSnapshots),
                    Map.copyOf(taskStates),
                    Map.copyOf(actualSeq),
                    odometerEndKm,
                    shiftOpen,
                    Set.copyOf(incidents));
        }
    }
}
