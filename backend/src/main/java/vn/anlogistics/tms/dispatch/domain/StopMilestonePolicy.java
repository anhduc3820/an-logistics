package vn.anlogistics.tms.dispatch.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Quy tắc miền cho bắt đầu chuyến và mốc giờ tại điểm dừng (DRV-04; BR-11, BR-14, BR-16, Đ-29, Đ-39). Máy chủ không từ
 * chối sự kiện hợp lệ của tài xế đang giữ chuyến khi các mốc đến sai thứ tự: chỉ tiến trạng thái điểm về phía trước,
 * không ghi đè mốc đã có, và gắn cờ {@code out_of_order}.
 */
public final class StopMilestonePolicy {

    public static final String FLAG_GEOFENCE_MISMATCH = "geofence_mismatch";
    public static final String FLAG_OUT_OF_ORDER = "out_of_order";
    private static final BigDecimal MAX_ODOMETER_KM = new BigDecimal("999999999.9");

    private StopMilestonePolicy() {}

    public record StopSnapshot(
            StopStatus status,
            @Nullable Instant arrivedAt,
            @Nullable Instant workStartedAt,
            @Nullable Instant doneAt,
            @Nullable Instant departedAt,
            @Nullable HandledBy handledBy,
            boolean geofenceMismatch,
            @Nullable String skipReasonCode) {

        public static StopSnapshot initial(StopStatus status) {
            return new StopSnapshot(status, null, null, null, null, null, false, null);
        }

        public StopSnapshot withStatusAndDoneAt(StopStatus nextStatus, @Nullable Instant nextDoneAt) {
            Instant mergedDoneAt;
            if (doneAt == null) {
                mergedDoneAt = nextDoneAt;
            } else if (nextDoneAt == null) {
                mergedDoneAt = doneAt;
            } else {
                mergedDoneAt = nextDoneAt.isAfter(doneAt) ? nextDoneAt : doneAt;
            }
            return new StopSnapshot(
                    nextStatus,
                    arrivedAt,
                    workStartedAt,
                    mergedDoneAt,
                    departedAt,
                    handledBy,
                    geofenceMismatch,
                    skipReasonCode);
        }
    }

    public record OrderedStop(
            UUID id,
            int seq,
            @Nullable Integer actualSeq,
            StopStatus status,
            @Nullable Instant arrivedAt,
            @Nullable Instant departedAt) {

        public int effectiveSeq() {
            return actualSeq != null ? actualSeq : seq;
        }
    }

    public sealed interface StartDecision {
        record Apply(boolean outOfOrder) implements StartDecision {}

        record Conflict() implements StartDecision {}
    }

    public sealed interface MilestoneDecision {
        record Apply(StopSnapshot updated, boolean outOfOrder) implements MilestoneDecision {}

        record Conflict() implements MilestoneDecision {}
    }

    public sealed interface ReorderDecision {
        record Apply(List<UUID> orderedActiveStopIds, boolean outOfOrder) implements ReorderDecision {
            public Apply {
                orderedActiveStopIds = List.copyOf(orderedActiveStopIds);
            }
        }

        record Conflict() implements ReorderDecision {}

        record Rejected(String reasonCode) implements ReorderDecision {}
    }

    /** BR-14: bắt đầu chuyến bắt buộc có số km đầu hợp lệ ({@code numeric(10,1) >= 0}) và ảnh đồng hồ. */
    public static @Nullable String validateStartInput(
            @Nullable BigDecimal odometerKm, @Nullable String odometerPhotoKey) {
        if (odometerKm == null) {
            return "ODOMETER_REQUIRED";
        }
        if (odometerKm.signum() < 0
                || odometerKm.stripTrailingZeros().scale() > 1
                || odometerKm.compareTo(MAX_ODOMETER_KM) > 0) {
            return "ODOMETER_INVALID";
        }
        if (odometerPhotoKey == null || odometerPhotoKey.isBlank()) {
            return "ODOMETER_PHOTO_REQUIRED";
        }
        return null;
    }

    public static StartDecision decideStart(TripStatus tripStatus, boolean currentDriver) {
        if (!currentDriver) {
            return new StartDecision.Conflict();
        }
        return switch (tripStatus) {
            case ACCEPTED -> new StartDecision.Apply(false);
            case DISPATCHED -> new StartDecision.Apply(true);
            case IN_PROGRESS -> new StartDecision.Conflict();
            case DRAFT, TRANSFERRED, COMPLETED, CANCELLED -> new StartDecision.Conflict();
        };
    }

    /** BR-14: km cuối không nhỏ hơn km đầu; thiếu một trong hai (đồng hồ hỏng) thì không so. */
    public static boolean isValidEndOdometer(@Nullable BigDecimal startKm, @Nullable BigDecimal endKm) {
        return startKm == null || endKm == null || endKm.compareTo(startKm) >= 0;
    }

    /** Chuyến kết thúc được khi mọi điểm đã xong, bỏ qua, huỷ hoặc chuyển xe (tab 5, Đ-04). */
    public static boolean canComplete(TripStatus tripStatus, boolean currentDriver, List<StopStatus> stops) {
        return currentDriver
                && (tripStatus == TripStatus.IN_PROGRESS || tripStatus == TripStatus.TRANSFERRED)
                && stops.stream().allMatch(s -> switch (s) {
                    case DONE, DONE_WITH_ISSUES, FAILED, SKIPPED, CANCELLED, TRANSFERRED -> true;
                    case PENDING, EN_ROUTE, ARRIVED, IN_SERVICE -> false;
                });
    }

    public static MilestoneDecision onArrive(
            TripStatus tripStatus,
            boolean currentDriver,
            StopSnapshot current,
            Instant at,
            boolean arrivalGeofenceMismatch) {
        if (!canActOnStop(tripStatus, currentDriver, current.status())) {
            return new MilestoneDecision.Conflict();
        }
        boolean tripOutOfOrder = tripStatus != TripStatus.IN_PROGRESS;
        // Đ-29: quay lại điểm đã SKIPPED khi nhận STOP_ARRIVED -> chuyển sang ARRIVED hợp lệ, không phải sai thứ tự
        boolean stopInOrder = current.status() == StopStatus.PENDING
                || current.status() == StopStatus.EN_ROUTE
                || current.status() == StopStatus.SKIPPED;
        boolean outOfOrder = tripOutOfOrder || !stopInOrder;

        StopStatus nextStatus = stopInOrder ? StopStatus.ARRIVED : current.status();
        Instant nextArrivedAt =
                current.status() == StopStatus.SKIPPED || current.arrivedAt() == null ? at : current.arrivedAt();
        boolean nextMismatch = current.status() == StopStatus.SKIPPED
                ? arrivalGeofenceMismatch
                : (current.geofenceMismatch() || arrivalGeofenceMismatch);

        return new MilestoneDecision.Apply(
                new StopSnapshot(
                        nextStatus,
                        nextArrivedAt,
                        current.workStartedAt(),
                        current.doneAt(),
                        current.departedAt(),
                        current.handledBy(),
                        nextMismatch,
                        current.skipReasonCode()),
                outOfOrder);
    }

    public static MilestoneDecision onWorkStart(
            TripStatus tripStatus, boolean currentDriver, StopSnapshot current, HandledBy handledBy, Instant at) {
        if (!canActOnStop(tripStatus, currentDriver, current.status())) {
            return new MilestoneDecision.Conflict();
        }
        boolean tripOutOfOrder = tripStatus != TripStatus.IN_PROGRESS;
        boolean stopInOrder = current.status() == StopStatus.ARRIVED;
        boolean outOfOrder = tripOutOfOrder || !stopInOrder;

        StopStatus nextStatus = isTerminalWorkStatus(current.status()) ? current.status() : StopStatus.IN_SERVICE;
        Instant nextWorkStarted = current.workStartedAt() != null ? current.workStartedAt() : at;
        HandledBy nextHandledBy = current.handledBy() != null ? current.handledBy() : handledBy;

        return new MilestoneDecision.Apply(
                new StopSnapshot(
                        nextStatus,
                        current.arrivedAt(),
                        nextWorkStarted,
                        current.doneAt(),
                        current.departedAt(),
                        nextHandledBy,
                        current.geofenceMismatch(),
                        current.skipReasonCode()),
                outOfOrder);
    }

    public static MilestoneDecision onDepart(
            TripStatus tripStatus, boolean currentDriver, StopSnapshot current, Instant at) {
        if (!canActOnStop(tripStatus, currentDriver, current.status())) {
            return new MilestoneDecision.Conflict();
        }
        boolean tripOutOfOrder = tripStatus != TripStatus.IN_PROGRESS;
        boolean stopInOrder = isTerminalWorkStatus(current.status()) && current.departedAt() == null;
        boolean outOfOrder = tripOutOfOrder || !stopInOrder;

        Instant nextDeparted = current.departedAt() != null ? current.departedAt() : at;
        return new MilestoneDecision.Apply(
                new StopSnapshot(
                        current.status(),
                        current.arrivedAt(),
                        current.workStartedAt(),
                        current.doneAt(),
                        nextDeparted,
                        current.handledBy(),
                        current.geofenceMismatch(),
                        current.skipReasonCode()),
                outOfOrder);
    }

    public static MilestoneDecision onSkip(
            TripStatus tripStatus, boolean currentDriver, StopSnapshot current, String reasonCode, Instant at) {
        if (!canActOnStop(tripStatus, currentDriver, current.status())) {
            return new MilestoneDecision.Conflict();
        }
        boolean tripOutOfOrder = tripStatus != TripStatus.IN_PROGRESS;
        // Nếu điểm đã bắt đầu bốc/dỡ hoặc kết thúc, hoặc đã có mốc ARRIVED mới hơn thời điểm bỏ qua (quay lại đã đến
        // trước):
        // giữ nguyên trạng thái tiến xa hơn, chỉ ghi bổ sung lý do bỏ qua và gắn cờ out_of_order.
        boolean returnedLater =
                current.arrivedAt() != null && current.arrivedAt().isAfter(at);
        boolean canTransitionToSkipped = !returnedLater
                && (current.status() == StopStatus.PENDING
                        || current.status() == StopStatus.EN_ROUTE
                        || current.status() == StopStatus.ARRIVED);

        if (!canTransitionToSkipped) {
            String nextReason = current.skipReasonCode() != null ? current.skipReasonCode() : reasonCode;
            return new MilestoneDecision.Apply(
                    new StopSnapshot(
                            current.status(),
                            current.arrivedAt(),
                            current.workStartedAt(),
                            current.doneAt(),
                            current.departedAt(),
                            current.handledBy(),
                            current.geofenceMismatch(),
                            nextReason),
                    true);
        }

        return new MilestoneDecision.Apply(
                new StopSnapshot(
                        StopStatus.SKIPPED,
                        current.arrivedAt(),
                        current.workStartedAt(),
                        current.doneAt(),
                        current.departedAt(),
                        current.handledBy(),
                        current.geofenceMismatch(),
                        reasonCode),
                tripOutOfOrder);
    }

    public static ReorderDecision decideReorder(
            TripStatus tripStatus, boolean currentDriver, List<OrderedStop> tripStops, List<UUID> requestedStopIds) {
        if (requestedStopIds.isEmpty() || new HashSet<>(requestedStopIds).size() != requestedStopIds.size()) {
            return new ReorderDecision.Rejected("STOP_SEQUENCE_INVALID");
        }
        var allIds = tripStops.stream().map(OrderedStop::id).toList();
        if (!new HashSet<>(allIds).containsAll(requestedStopIds)) {
            return new ReorderDecision.Rejected("STOP_SEQUENCE_INVALID");
        }
        if (!currentDriver || (tripStatus != TripStatus.IN_PROGRESS && tripStatus != TripStatus.ACCEPTED)) {
            return new ReorderDecision.Conflict();
        }
        var activeIds = tripStops.stream()
                .filter(s -> s.status() != StopStatus.CANCELLED && s.status() != StopStatus.TRANSFERRED)
                .map(OrderedStop::id)
                .toList();
        var requestedSet = new HashSet<>(requestedStopIds);
        // Cho phép gửi đúng tập điểm hiệu lực hoặc toàn bộ điểm của chuyến (bỏ qua điểm CANCELLED/TRANSFERRED)
        var filteredActive =
                requestedStopIds.stream().filter(activeIds::contains).toList();
        if (filteredActive.size() != activeIds.size() || !requestedSet.containsAll(activeIds)) {
            // Điều phối đã thêm hoặc huỷ điểm trong lúc mất sóng -> xung đột đồng bộ (BR-16)
            return new ReorderDecision.Conflict();
        }
        return new ReorderDecision.Apply(filteredActive, tripStatus != TripStatus.IN_PROGRESS);
    }

    /**
     * Đ-39 #5: khi chuyến đang {@code IN_PROGRESS} và chưa có điểm nào đang ở trạng thái dở dang tại điểm, chọn điểm
     * {@code PENDING} đầu tiên theo {@code coalesce(actual_seq, seq), seq} để chuyển sang {@code EN_ROUTE}.
     */
    public static Optional<UUID> nextEnRouteStopId(TripStatus tripStatus, List<OrderedStop> stops) {
        if (tripStatus != TripStatus.IN_PROGRESS) {
            return Optional.empty();
        }
        var sorted = stops.stream()
                .filter(s -> s.status() != StopStatus.CANCELLED && s.status() != StopStatus.TRANSFERRED)
                .sorted(Comparator.comparingInt(OrderedStop::effectiveSeq).thenComparingInt(OrderedStop::seq))
                .toList();

        boolean hasActiveStop = sorted.stream().anyMatch(s -> switch (s.status()) {
            case EN_ROUTE, ARRIVED, IN_SERVICE -> true;
            case DONE, DONE_WITH_ISSUES, FAILED -> s.departedAt() == null;
            case PENDING, SKIPPED, CANCELLED, TRANSFERRED -> false;
        });
        if (hasActiveStop) {
            return Optional.empty();
        }
        return sorted.stream()
                .filter(s -> s.status() == StopStatus.PENDING)
                .map(OrderedStop::id)
                .findFirst();
    }

    public static boolean isTerminalWorkStatus(StopStatus status) {
        return status == StopStatus.DONE || status == StopStatus.DONE_WITH_ISSUES || status == StopStatus.FAILED;
    }

    private static boolean canActOnStop(TripStatus tripStatus, boolean currentDriver, StopStatus stopStatus) {
        if (!currentDriver) {
            return false;
        }
        if (tripStatus != TripStatus.IN_PROGRESS && tripStatus != TripStatus.ACCEPTED) {
            return false;
        }
        return stopStatus != StopStatus.CANCELLED && stopStatus != StopStatus.TRANSFERRED;
    }
}
