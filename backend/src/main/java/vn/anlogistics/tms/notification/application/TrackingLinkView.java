package vn.anlogistics.tms.notification.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Đường dẫn theo dõi của một đơn (TRK-04); {@code url} là đường dẫn đầy đủ để dán cho khách. */
public record TrackingLinkView(
        UUID id,
        UUID orderId,
        String code,
        String url,
        @Nullable Instant expiresAt,
        long version) {}
