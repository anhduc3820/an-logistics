package vn.anlogistics.tms.shared.events.identity;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Tài khoản bị khoá vì sai mật khẩu quá nhiều từ nhiều địa chỉ; {@code notification} báo quản trị (tab 7, Đ-72). */
public record AccountLocked(UUID eventId, Instant occurredAt, UUID companyId, UUID userId, Instant lockedUntil)
        implements DomainEvent {}
