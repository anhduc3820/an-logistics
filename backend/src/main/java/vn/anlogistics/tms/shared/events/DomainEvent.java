package vn.anlogistics.tms.shared.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Hợp đồng chung của sự kiện giữa phân hệ: record bất biến, tên ở thì quá khứ, có {@code eventId}, {@code occurredAt},
 * {@code companyId} và ID các đối tượng liên quan (tab 4 § Sự kiện nghiệp vụ, ADR-24). Nơi nhận idempotent theo
 * {@code eventId}.
 */
public interface DomainEvent {

    UUID eventId();

    Instant occurredAt();

    UUID companyId();
}
