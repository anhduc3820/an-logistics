package vn.anlogistics.tms.shared;

import java.util.Map;
import java.util.UUID;

/**
 * Tin trên luồng cập nhật trực tiếp (tab 4 § Cập nhật trực tiếp). Tin chỉ là gợi ý làm mới: {@code data} chỉ mang mã
 * định danh và trạng thái, giao diện tải lại nội dung qua API thường nên mất tin không làm sai dữ liệu.
 */
public record SseMessage(UUID companyId, Type type, Map<String, Object> data) {

    public enum Type {
        POSITION("position"),
        TRIP("trip"),
        WORK_ITEM("work-item"),
        HEARTBEAT("heartbeat");

        private final String eventName;

        Type(String eventName) {
            this.eventName = eventName;
        }

        /** Tên sự kiện SSE như trong tab 4. */
        public String eventName() {
            return eventName;
        }
    }

    public SseMessage {
        data = Map.copyOf(data);
    }
}
