package vn.anlogistics.tms.notification.application;

/**
 * Cổng gửi tin ra ngoài cho khách (ADR-28, tab 6 § Thông báo ra ngoài). Bản gửi thật là {@code SesEmailSender}; Zalo ZNS
 * sẽ là adapter thứ hai (P22-T04). Không bao giờ ném lỗi nghiệp vụ: lỗi trả về trong {@link Result}.
 */
public interface OutboundMessageSender {

    /** Kênh khớp {@code outbound_messages.channel}. */
    String channel();

    record Message(String recipient, String subject, String htmlBody, String textBody) {}

    sealed interface Result {

        record Sent() implements Result {}

        /** @param errorCode mã lỗi ngắn, không chứa địa chỉ nhận */
        record Failed(String errorCode) implements Result {}
    }

    Result send(Message message);
}
