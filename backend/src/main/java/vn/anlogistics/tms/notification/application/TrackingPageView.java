package vn.anlogistics.tms.notification.application;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Dữ liệu công khai của trang theo dõi (Đ-47, tab 7): không có tài xế, chữ ký, điểm hay hàng của đơn khác. Chuỗi đã
 * định dạng sẵn (giờ Việt Nam {@code dd/MM/yyyy HH:mm}); Thymeleaf escape khi in.
 */
record TrackingPageView(
        String orderCode,
        String statusLabel,
        boolean finished,
        List<PointView> points,
        @Nullable PositionView position) {

    record PointView(
            String title,
            @Nullable String locationName,
            @Nullable String window,
            @Nullable String arrivedAt,
            @Nullable String completedAt,
            String resultLabel,
            List<String> photoUrls) {}

    record PositionView(String mapUrl, String recordedAt) {}
}
