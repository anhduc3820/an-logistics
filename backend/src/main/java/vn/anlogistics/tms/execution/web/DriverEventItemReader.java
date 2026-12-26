package vn.anlogistics.tms.execution.web;

import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.execution.application.ProcessDriverEventsBatchUseCase.InvalidEvent;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine.IncomingEvent;
import vn.anlogistics.tms.execution.domain.EventLocation;
import vn.anlogistics.tms.execution.web.DriverEventsController.DriverEventItemRequest;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Đọc từng sự kiện của lô riêng rẽ, cùng quy tắc chặt như cả yêu cầu (từ chối trường lạ, kiểm trường bắt buộc). Một sự
 * kiện sai chỉ làm hỏng chính nó. Không đọc được {@code eventId} thì không trả được kết quả cho sự kiện đó, nên cả yêu
 * cầu bị từ chối.
 */
@Component
class DriverEventItemReader {

    private final JsonMapper json;
    private final Validator validator;

    DriverEventItemReader(JsonMapper json, Validator validator) {
        this.json = json;
        this.validator = validator;
    }

    record Items(List<IncomingEvent> valid, List<InvalidEvent> invalid) {}

    Items read(List<@Nullable Object> rawItems) {
        var valid = new ArrayList<IncomingEvent>();
        var invalid = new ArrayList<InvalidEvent>();
        for (int i = 0; i < rawItems.size(); i++) {
            JsonNode node = json.valueToTree(storable(rawItems.get(i)));
            UUID eventId = eventIdOf(node, i);
            try {
                var item = json.treeToValue(node, DriverEventItemRequest.class);
                if (validator.validate(item).isEmpty()) {
                    valid.add(toIncoming(item));
                } else {
                    invalid.add(new InvalidEvent(eventId, ErrorCode.VALIDATION_FAILED));
                }
            } catch (JacksonException ex) {
                invalid.add(new InvalidEvent(eventId, ErrorCode.MALFORMED_REQUEST));
            }
        }
        return new Items(List.copyOf(valid), List.copyOf(invalid));
    }

    /** PostgreSQL không lưu được U+0000: bỏ ký tự đó thay vì mất sự kiện của tài xế (Đ-77). */
    private static @Nullable Object storable(@Nullable Object value) {
        return switch (value) {
            case String text -> text.replace("\u0000", "");
            case List<?> list -> {
                var cleaned = new ArrayList<@Nullable Object>(list.size());
                list.forEach(item -> cleaned.add(storable(item)));
                yield cleaned;
            }
            case Map<?, ?> map -> {
                var cleaned = new LinkedHashMap<@Nullable Object, @Nullable Object>();
                map.forEach((key, item) -> cleaned.put(storable(key), storable(item)));
                yield cleaned;
            }
            case null, default -> value;
        };
    }

    private UUID eventIdOf(@Nullable JsonNode node, int index) {
        JsonNode id = node == null ? null : node.get("eventId");
        if (id != null && id.isString()) {
            try {
                UUID parsed = json.treeToValue(id, UUID.class);
                if (parsed != null) {
                    return parsed;
                }
            } catch (JacksonException ex) {
                // rơi xuống lỗi chung bên dưới
            }
        }
        throw new BusinessRuleViolation(
                ErrorCode.MALFORMED_REQUEST,
                List.of(new FieldViolation(
                        "events[" + index + "].eventId", "INVALID", "Sự kiện phải có eventId dạng UUID")));
    }

    private static IncomingEvent toIncoming(DriverEventItemRequest item) {
        var location = item.location();
        return new IncomingEvent(
                item.eventId(),
                item.type(),
                item.tripId(),
                item.stopId(),
                item.stopTaskId(),
                item.deviceTime(),
                location != null ? new EventLocation(location.lat(), location.lon(), location.accuracyM()) : null,
                item.appVersion(),
                item.payload() != null ? item.payload() : Map.of());
    }
}
