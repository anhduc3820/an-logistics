package vn.anlogistics.tms.documents.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Điều kiện lọc danh sách chứng từ gốc.
 *
 * @param orderIds chỉ lấy chứng từ của các đơn này; {@code null} là không lọc
 * @param from bản ghi tạo từ thời điểm này (gồm cả); bản ghi sinh khi tạo đơn
 * @param to bản ghi tạo trước thời điểm này (không gồm)
 */
public record PaperworkFilter(
        @Nullable PaperworkStatus status,
        @Nullable UUID driverId,
        @Nullable UUID customerId,
        @Nullable List<UUID> orderIds,
        @Nullable Instant from,
        @Nullable Instant to) {}
