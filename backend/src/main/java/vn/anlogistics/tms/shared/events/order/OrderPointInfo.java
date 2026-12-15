package vn.anlogistics.tms.shared.events.order;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Một điểm của đơn ở lượt mới nhất, mang trong {@code OrderCreated} và {@code OrderUpdated} để {@code notification}
 * dựng bản chiếu cho trang theo dõi (Đ-47, ADR-22).
 *
 * @param locationName tên hiển thị của điểm: địa chỉ chữ của điểm; {@code null} khi điểm chỉ có địa điểm danh mục
 */
public record OrderPointInfo(
        UUID orderPointId,
        String type,
        int seq,
        @Nullable String locationName,
        @Nullable Instant windowFrom,
        @Nullable Instant windowTo) {}
