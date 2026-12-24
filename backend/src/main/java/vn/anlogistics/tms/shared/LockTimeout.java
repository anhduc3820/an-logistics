package vn.anlogistics.tms.shared;

/**
 * Giới hạn thời gian đợi khoá trong giao dịch hiện tại: người thao tác nhận 503 kèm {@code Retry-After} thay vì chờ mãi
 * (tab 4 § Mã lỗi).
 */
public final class LockTimeout {

    /** Chạy trong giao dịch, trước câu lệnh lấy khoá; tự hết hiệu lực khi giao dịch kết thúc. */
    public static final String SET_FOR_TRANSACTION = "select set_config('lock_timeout', '5s', true)";

    private LockTimeout() {}
}
