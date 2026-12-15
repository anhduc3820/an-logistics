package vn.anlogistics.tms.shared.events.masterdata;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.anlogistics.tms.shared.events.DomainEvent;

/**
 * Cấu hình thông báo của khách hàng đổi (PLT-07, Đ-47). {@code notification} giữ bản sao để gửi mà không gọi
 * {@code masterdata}.
 *
 * @param events các sự việc được gửi: {@code PICKED_UP, DELIVERED, DELIVERY_FAILED, STATEMENT_READY}
 */
public record CustomerNotificationSettingsChanged(
        UUID eventId,
        Instant occurredAt,
        UUID companyId,
        UUID customerId,
        boolean emailEnabled,
        List<String> emails,
        List<String> events)
        implements DomainEvent {

    public CustomerNotificationSettingsChanged {
        emails = List.copyOf(emails);
        events = List.copyOf(events);
    }
}
