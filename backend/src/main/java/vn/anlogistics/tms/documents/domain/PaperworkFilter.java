package vn.anlogistics.tms.documents.domain;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Điều kiện lọc danh sách chứng từ gốc. */
public record PaperworkFilter(
        @Nullable PaperworkStatus status,
        @Nullable UUID driverId,
        @Nullable UUID customerId) {}
