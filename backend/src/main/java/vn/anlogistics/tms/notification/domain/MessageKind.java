package vn.anlogistics.tms.notification.domain;

import java.util.Optional;

/** Sự việc gửi cho khách hàng hợp đồng (PLT-07, Đ-47). Giá trị lưu ở {@code customer_notification_settings.events}. */
public enum MessageKind {
    PICKED_UP,
    DELIVERED,
    DELIVERY_FAILED,
    STATEMENT_READY;

    /** Trạng thái cuối của đơn dẫn tới tin nào; các trạng thái khác (kể cả huỷ) không gửi gì. */
    public static Optional<MessageKind> forOrderStatus(String orderStatus) {
        return switch (orderStatus) {
            case "DONE", "DONE_WITH_ISSUES" -> Optional.of(DELIVERED);
            case "FAILED" -> Optional.of(DELIVERY_FAILED);
            default -> Optional.empty();
        };
    }
}
