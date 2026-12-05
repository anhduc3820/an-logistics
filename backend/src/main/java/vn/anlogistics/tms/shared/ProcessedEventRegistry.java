package vn.anlogistics.tms.shared;

import java.util.UUID;

/**
 * Hợp đồng dùng chung cho các listener idempotent ghi nhận sự kiện đã xử lý vào {@code shared.processed_events}
 * (Đ-31). Gọi trong giao dịch của listener; trả {@code true} ở lần đầu tiên và {@code false} nếu sự kiện đã được xử lý.
 */
public interface ProcessedEventRegistry {

    boolean firstTime(String listener, UUID eventId);
}
