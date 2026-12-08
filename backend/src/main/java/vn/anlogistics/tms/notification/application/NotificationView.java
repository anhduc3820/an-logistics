package vn.anlogistics.tms.notification.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.notification.infrastructure.NotificationStore;

/** @param refId đối tượng để mở khi bấm, vd. ID chuyến khi {@code refType = Trip} */
public record NotificationView(
        UUID id,
        String type,
        String priority,
        String title,
        @Nullable String refType,
        @Nullable UUID refId,
        Instant createdAt,
        @Nullable Instant readAt) {

    static NotificationView of(NotificationStore.NotificationRow row) {
        return new NotificationView(
                row.id(),
                row.type(),
                row.priority(),
                row.title(),
                row.refType(),
                row.refId(),
                row.createdAt(),
                row.readAt());
    }
}
