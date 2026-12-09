package vn.anlogistics.tms.execution.domain;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Bộ máy miền thuần Java xử lý lô sự kiện tài xế theo BR-15 (idempotent theo {@code eventId}, {@code REJECTED} không
 * lưu), BR-17 (gắn cờ {@code clock_skew}) và BR-28 (lọc toạ độ theo ca và đồng ý).
 */
public final class DriverEventBatchEngine {

    public static final int MAX_BATCH_SIZE = 50;

    private static final Comparator<IncomingEvent> BY_DEVICE_TIME =
            Comparator.comparing(IncomingEvent::deviceTime).thenComparing(IncomingEvent::eventId);

    private DriverEventBatchEngine() {}

    public record IncomingEvent(
            UUID eventId,
            String type,
            @Nullable UUID tripId,
            @Nullable UUID stopId,
            @Nullable UUID stopTaskId,
            Instant deviceTime,
            @Nullable EventLocation location,
            @Nullable String appVersion,
            Map<String, Object> payload) {

        public IncomingEvent {
            // trường tuỳ chọn gửi null coi như không gửi: Map.copyOf ném NPE và làm hỏng cả lô
            payload = payload == null
                    ? Map.of()
                    : payload.entrySet().stream()
                            .filter(e -> e.getValue() != null)
                            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        }
    }

    public record HandlerDecision(
            DriverEventBatchResult result,
            List<String> flags,
            @Nullable String rejectReason,
            boolean persistEvent,
            @Nullable Runnable afterEventPersisted) {

        public HandlerDecision {
            flags = List.copyOf(flags);
        }

        public HandlerDecision(
                DriverEventBatchResult result,
                List<String> flags,
                @Nullable String rejectReason,
                boolean persistEvent) {
            this(result, flags, rejectReason, persistEvent, null);
        }

        public static HandlerDecision applied() {
            return new HandlerDecision(DriverEventBatchResult.APPLIED, List.of(), null, true, null);
        }

        public static HandlerDecision appliedAfterPersist(Runnable afterEventPersisted) {
            return new HandlerDecision(DriverEventBatchResult.APPLIED, List.of(), null, true, afterEventPersisted);
        }

        public static HandlerDecision appliedWithFlags(List<String> flags) {
            return new HandlerDecision(DriverEventBatchResult.APPLIED_WITH_FLAGS, flags, null, true, null);
        }

        public static HandlerDecision appliedWithFlags(List<String> flags, @Nullable Runnable afterEventPersisted) {
            return new HandlerDecision(
                    DriverEventBatchResult.APPLIED_WITH_FLAGS, flags, null, true, afterEventPersisted);
        }

        public static HandlerDecision conflict(List<String> flags) {
            return new HandlerDecision(DriverEventBatchResult.CONFLICT, flags, null, true, null);
        }

        public static HandlerDecision rejected(String reason) {
            return new HandlerDecision(DriverEventBatchResult.REJECTED, List.of(), reason, false, null);
        }

        public static HandlerDecision transientApplied(List<String> flags) {
            DriverEventBatchResult res =
                    flags.isEmpty() ? DriverEventBatchResult.APPLIED : DriverEventBatchResult.APPLIED_WITH_FLAGS;
            return new HandlerDecision(res, flags, null, false, null);
        }
    }

    public record EventOutcome(
            UUID eventId,
            DriverEventBatchResult result,
            List<String> flags,
            @Nullable String rejectReason,
            @Nullable EventLocation acceptedLocation) {

        public EventOutcome {
            flags = List.copyOf(flags);
        }
    }

    @FunctionalInterface
    public interface EventHandlerFn {
        HandlerDecision handle(IncomingEvent event, @Nullable EventLocation acceptedLocation);
    }

    public interface EventStorePort {
        boolean existsById(UUID eventId);

        boolean insertIfAbsent(
                IncomingEvent event,
                DriverEventStoredResult storedResult,
                List<String> flags,
                @Nullable EventLocation acceptedLocation);
    }

    public static List<IncomingEvent> sortByDeviceTime(List<IncomingEvent> events) {
        return events.stream().sorted(BY_DEVICE_TIME).toList();
    }

    public static EventOutcome processSingle(
            IncomingEvent event,
            Instant serverTime,
            int maxSkewMinutes,
            boolean inActiveShift,
            boolean hasActiveConsent,
            EventStorePort store,
            EventHandlerFn handler) {
        if (store.existsById(event.eventId())) {
            return new EventOutcome(event.eventId(), DriverEventBatchResult.DUPLICATE, List.of(), null, null);
        }

        EventLocation acceptedLocation =
                LocationPrivacyPolicy.filter(event.location(), inActiveShift, hasActiveConsent);

        HandlerDecision decision = handler.handle(event, acceptedLocation);
        if (decision.result() == DriverEventBatchResult.REJECTED) {
            return new EventOutcome(
                    event.eventId(), DriverEventBatchResult.REJECTED, List.of(), decision.rejectReason(), null);
        }

        var mergedFlags = new LinkedHashSet<>(decision.flags());
        if (ClockSkewPolicy.isSkewed(event.deviceTime(), serverTime, maxSkewMinutes)) {
            mergedFlags.add(ClockSkewPolicy.FLAG_CLOCK_SKEW);
        }
        List<String> finalFlags = List.copyOf(mergedFlags);

        DriverEventBatchResult finalResult =
                (decision.result() == DriverEventBatchResult.APPLIED && !finalFlags.isEmpty())
                        ? DriverEventBatchResult.APPLIED_WITH_FLAGS
                        : decision.result();

        if (!decision.persistEvent()) {
            return new EventOutcome(event.eventId(), finalResult, finalFlags, null, acceptedLocation);
        }

        DriverEventStoredResult storedResult = finalResult
                .toStoredResult()
                .orElseThrow(() -> new IllegalStateException("Unexpected non-storable result: " + finalResult));

        boolean inserted = store.insertIfAbsent(event, storedResult, finalFlags, acceptedLocation);
        if (!inserted) {
            return new EventOutcome(event.eventId(), DriverEventBatchResult.DUPLICATE, List.of(), null, null);
        }
        if (decision.afterEventPersisted() != null) {
            decision.afterEventPersisted().run();
        }
        return new EventOutcome(event.eventId(), finalResult, finalFlags, null, acceptedLocation);
    }
}
