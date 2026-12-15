package vn.anlogistics.tms.notification.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Một tin đã gửi cho khách; địa chỉ nhận đã che ({@code a***@domain}). */
public record OutboundMessageView(
        UUID id,
        String channel,
        String recipient,
        String status,
        @Nullable String errorCode,
        @Nullable Instant sentAt,
        Instant createdAt) {}
