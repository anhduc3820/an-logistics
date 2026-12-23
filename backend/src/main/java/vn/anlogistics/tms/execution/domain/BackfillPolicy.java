package vn.anlogistics.tms.execution.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Điều kiện của một lần nhập bù (BR-18, Đ-42): lý do nhóm {@code BACKFILL}, ít nhất một ảnh chứng từ, và chỉ các mốc
 * của chuyến. Hàm thuần.
 */
public final class BackfillPolicy {

    private static final Set<String> ALLOWED_TYPES = Set.of(
            "TRIP_STARTED",
            "STOP_ARRIVED",
            "STOP_WORK_STARTED",
            "TASK_COMPLETED",
            "TASK_ISSUE_REPORTED",
            "TASK_FAILED",
            "STOP_SKIPPED",
            "STOP_DEPARTED",
            "TRIP_COMPLETED");

    private BackfillPolicy() {}

    public static boolean allows(@Nullable String eventType) {
        return eventType != null && ALLOWED_TYPES.contains(eventType);
    }

    /** Kết quả công việc kéo theo dữ kiện "người bốc xếp" của điểm. */
    private static final Set<String> NEEDS_HANDLED_BY = Set.of("TASK_COMPLETED", "TASK_ISSUE_REPORTED");

    public record Entry(
            String type,
            Instant at,
            @Nullable UUID stopId,
            @Nullable String handledBy) {}

    /**
     * @param reasons mã lý do đang dùng của nhóm {@code BACKFILL}, kèm cờ bắt buộc ghi chú
     * @param stopsWithHandledBy điểm đã có người bốc xếp trên máy chủ
     * @return rỗng khi được phép nhập
     */
    public static List<FieldViolation> check(
            @Nullable String reasonCode,
            @Nullable String note,
            Map<String, Boolean> reasons,
            List<String> documentPhotoKeys,
            List<Entry> events,
            Set<UUID> stopsWithHandledBy,
            Instant now) {
        var violations = new ArrayList<FieldViolation>();
        if (reasonCode == null || reasonCode.isBlank()) {
            violations.add(new FieldViolation("reasonCode", "REASON_REQUIRED", "Nhập bù phải chọn lý do"));
        } else if (!reasons.containsKey(reasonCode)) {
            violations.add(new FieldViolation("reasonCode", "REASON_UNKNOWN", "Lý do không còn dùng"));
        } else if (Boolean.TRUE.equals(reasons.get(reasonCode)) && (note == null || note.isBlank())) {
            violations.add(new FieldViolation("note", "REASON_NOTE_REQUIRED", "Lý do này cần ghi chú"));
        }
        if (documentPhotoKeys.isEmpty()) {
            violations.add(new FieldViolation(
                    "documentPhotoKeys", "DOCUMENT_PHOTO_REQUIRED", "Nhập bù phải có ít nhất một ảnh chứng từ"));
        }
        if (events.stream().anyMatch(e -> !ALLOWED_TYPES.contains(e.type()))) {
            violations.add(new FieldViolation("events", "EVENT_TYPE_NOT_ALLOWED", "Loại sự kiện không nhập bù được"));
        }
        if (missesHandledBy(events, stopsWithHandledBy)) {
            violations.add(new FieldViolation(
                    "events", "HANDLED_BY_REQUIRED", "Phải chọn người bốc xếp cho điểm có kết quả công việc (Đ-48)"));
        }
        if (events.stream().anyMatch(e -> e.at().isAfter(now))) {
            violations.add(new FieldViolation("events", "EVENT_TIME_IN_FUTURE", "Giờ nhập bù không được ở tương lai"));
        }
        return violations;
    }

    private static boolean missesHandledBy(List<Entry> events, Set<UUID> stopsWithHandledBy) {
        var provided = new HashSet<>(stopsWithHandledBy);
        for (var e : events) {
            String handledBy = e.handledBy();
            if (e.type().equals("STOP_WORK_STARTED") && handledBy != null && !handledBy.isBlank()) {
                provided.add(e.stopId());
            }
        }
        // thiếu stopId thì handler tự từ chối sự kiện
        return events.stream()
                .anyMatch(e ->
                        NEEDS_HANDLED_BY.contains(e.type()) && e.stopId() != null && !provided.contains(e.stopId()));
    }
}
