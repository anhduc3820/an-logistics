package vn.anlogistics.tms.notification.application;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Trạng thái một tích hợp ngoài: chỉ tên, bật hay tắt và thời điểm; không khoá, địa chỉ hay nội dung lỗi (ENG-505). */
public record IntegrationView(
        Integration name,
        State state,
        @Nullable Instant lastSuccessAt,
        @Nullable Instant lastErrorAt) {

    public enum Integration {
        PUSH,
        EMAIL,
        GEOCODING,
        VEHICLE_TRACKING,
        FILE_STORAGE
    }

    /** {@code OFF} cả khi chạy bản giả lập: không có gì thật sự ra khỏi hệ thống. */
    public enum State {
        ON,
        OFF
    }
}
