package vn.anlogistics.tms.shared.events.identity;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Tài khoản vừa bị khoá bởi quản trị; {@code dispatch} báo các chuyến còn mở của tài xế (BR-08, Đ-74). */
public record UserDisabled(UUID eventId, Instant occurredAt, UUID companyId, UUID userId) implements DomainEvent {}
