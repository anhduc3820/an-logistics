package vn.anlogistics.tms.execution.domain;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Sự kiện điện thoại không gửi vào được, đọc dễ dãi: chỉ cần {@code eventId}, giá trị không dùng được thì để trống
 * (Đ-62). Trường lạ và mọi toạ độ bị bỏ (BR-28).
 *
 * @param sentId mã đúng như điện thoại gửi, để trả lại trong danh sách đã nhận
 * @param id mã dòng; mã gửi lên không phải UUID thì suy ra từ công ty và chuỗi đó, gửi lại vẫn ra đúng mã cũ
 */
public record UndeliveredEvent(
        String sentId,
        UUID id,
        @Nullable String type,
        @Nullable UUID tripId,
        @Nullable UUID stopId,
        @Nullable UUID stopTaskId,
        @Nullable Instant deviceTime,
        @Nullable String appVersion,
        String reasonCode,
        Map<String, Object> payload) {

    public static final String REASON_UNSPECIFIED = "UNSPECIFIED";

    private static final int MAX_TYPE = 100;
    private static final int MAX_APP_VERSION = 50;
    private static final int UUID_LENGTH = 36;
    private static final Pattern REASON = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");
    private static final Instant EARLIEST = Instant.parse("2000-01-01T00:00:00Z");
    private static final Instant LATEST = Instant.parse("2100-01-01T00:00:00Z");
    private static final Set<String> COORDINATE_KEYS = Set.of("location", "lat", "lon", "lng", "latitude", "longitude");

    /** @return rỗng khi không có mã sự kiện: không xác nhận được nên điện thoại phải giữ lại */
    public static Optional<UndeliveredEvent> read(@Nullable Object raw, UUID companyId) {
        if (!(raw instanceof Map<?, ?> item)
                || item.get("eventId") == null
                || item.get("eventId").toString().isBlank()) {
            return Optional.empty();
        }
        String sentId = item.get("eventId").toString();
        UUID parsed = uuid(sentId);
        String reason = text(item.get("reasonCode"), Integer.MAX_VALUE);
        return Optional.of(new UndeliveredEvent(
                sentId,
                parsed != null
                        ? parsed
                        : UUID.nameUUIDFromBytes((companyId + ":" + sentId).getBytes(StandardCharsets.UTF_8)),
                text(item.get("type"), MAX_TYPE),
                uuid(item.get("tripId")),
                uuid(item.get("stopId")),
                uuid(item.get("stopTaskId")),
                time(item.get("deviceTime")),
                text(item.get("appVersion"), MAX_APP_VERSION),
                reason != null && REASON.matcher(reason).matches() ? reason : REASON_UNSPECIFIED,
                payload(item.get("payload"))));
    }

    private static @Nullable UUID uuid(@Nullable Object value) {
        if (!(value instanceof String text) || text.length() != UUID_LENGTH) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static @Nullable Instant time(@Nullable Object value) {
        if (!(value instanceof String text)) {
            return null;
        }
        try {
            Instant time = OffsetDateTime.parse(text).toInstant();
            return time.isBefore(EARLIEST) || time.isAfter(LATEST) ? null : time;
        } catch (DateTimeException ex) {
            return null;
        }
    }

    private static @Nullable String text(@Nullable Object value, int maxLength) {
        if (!(value instanceof String raw)) {
            return null;
        }
        String text = storable(raw);
        if (text.isBlank()) {
            return null;
        }
        return text.length() <= maxLength ? text : storable(text.substring(0, maxLength));
    }

    private static Map<String, Object> payload(@Nullable Object value) {
        if (value == null) {
            return Map.of();
        }
        return value instanceof Map<?, ?> map ? cleanMap(map) : Map.of("value", clean(value));
    }

    private static Object clean(Object value) {
        return switch (value) {
            case String text -> storable(text);
            case Map<?, ?> map -> cleanMap(map);
            case List<?> list ->
                list.stream()
                        .filter(Objects::nonNull)
                        .map(UndeliveredEvent::clean)
                        .toList();
            default -> value;
        };
    }

    private static Map<String, Object> cleanMap(Map<?, ?> map) {
        var cleaned = new LinkedHashMap<String, Object>();
        map.forEach((key, value) -> {
            String name = storable(String.valueOf(key));
            if (value != null && !COORDINATE_KEYS.contains(name.toLowerCase(Locale.ROOT))) {
                cleaned.put(name, clean(value));
            }
        });
        return cleaned;
    }

    /** {@code jsonb} và {@code text} của PostgreSQL không nhận U+0000; nửa cặp surrogate thành dấu hỏi. */
    private static String storable(String text) {
        return new String(text.replace("\u0000", "").getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
    }
}
