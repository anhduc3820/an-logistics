package vn.anlogistics.tms.notification.application;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Nội bộ phân hệ: gửi đẩy sau khi thông báo đã được ghi, ngoài giao dịch ghi. */
record PushRequested(
        UUID eventId,
        UUID companyId,
        UUID userId,
        String type,
        @Nullable UUID tripId,
        String title,
        boolean urgent) {}
