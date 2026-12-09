package vn.anlogistics.tms.shared;

/** Phát tin lên luồng cập nhật trực tiếp (ADR-12, ADR-20); cài đặt ở {@code shared.infrastructure.SseHub}. */
public interface SsePublisher {

    /**
     * Đặt tin vào hàng phát sau commit của giao dịch đang chạy (rollback thì không phát); không có giao dịch thì phát
     * ngay. Không bao giờ ném lỗi: Redis hỏng chỉ làm mất tin.
     */
    void publishAfterCommit(SseMessage message);
}
