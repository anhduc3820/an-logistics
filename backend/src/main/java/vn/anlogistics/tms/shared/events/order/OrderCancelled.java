package vn.anlogistics.tms.shared.events.order;

import java.time.Instant;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/** Đơn bị huỷ. {@code dispatch} huỷ việc tại điểm và báo tài xế (P10), {@code settlement} cập nhật dòng. */
public record OrderCancelled(
        UUID eventId, Instant occurredAt, UUID companyId, UUID orderId, String reasonCode, boolean lateCancel)
        implements DomainEvent {}
