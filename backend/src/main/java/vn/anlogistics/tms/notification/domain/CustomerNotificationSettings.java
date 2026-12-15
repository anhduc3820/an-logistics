package vn.anlogistics.tms.notification.domain;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Bản sao cấu hình thông báo của khách, cập nhật từ {@code CustomerNotificationSettingsChanged} (Đ-47). Mặc định tắt,
 * nên khách chưa có dòng nào thì không nhận gì.
 */
public record CustomerNotificationSettings(
        UUID customerId, UUID companyId, boolean emailEnabled, List<String> emails, Set<MessageKind> events) {

    public CustomerNotificationSettings {
        emails = List.copyOf(emails);
        events = Set.copyOf(events);
    }

    /** Các email nhận tin {@code kind}; rỗng khi tắt email hoặc khách không chọn sự việc này. */
    public List<String> emailRecipients(MessageKind kind) {
        return emailEnabled && events.contains(kind) ? emails : List.of();
    }
}
