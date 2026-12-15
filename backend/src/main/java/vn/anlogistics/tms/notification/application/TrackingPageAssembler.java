package vn.anlogistics.tms.notification.application;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.notification.domain.TrackedOrder;
import vn.anlogistics.tms.tracking.TrackingApi.VehiclePosition;

/** Dựng {@link TrackingPageView} từ bản chiếu; chỉ lấy những gì được phép hiện công khai (Đ-47). */
final class TrackingPageAssembler {

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ROOT);

    private static final Map<String, String> STATUS = Map.ofEntries(
            Map.entry("UNASSIGNED", "Đã tiếp nhận"),
            Map.entry("RESCHEDULED", "Đã hẹn lại"),
            Map.entry("ASSIGNED", "Đã xếp xe"),
            Map.entry("PICKING_UP", "Đang lấy hàng"),
            Map.entry("IN_TRANSIT", "Đang vận chuyển"),
            Map.entry("PARTIALLY_DONE", "Đã giao một phần"),
            Map.entry("DONE", "Đã giao xong"),
            Map.entry("DONE_WITH_ISSUES", "Đã giao, có phát sinh"),
            Map.entry("FAILED", "Giao không thành công"),
            Map.entry("CANCELLED", "Đã huỷ"));

    private static final Map<String, String> RESULT = Map.of(
            "DONE", "Hoàn thành",
            "DONE_WITH_ISSUES", "Hoàn thành, có phát sinh",
            "FAILED", "Không thành công");

    private TrackingPageAssembler() {}

    static TrackingPageView assemble(TrackedOrder order, Optional<VehiclePosition> position, String code) {
        var points = new ArrayList<TrackingPageView.PointView>();
        int photoIndex = 0;
        for (var p : order.points()) {
            var photoUrls = new ArrayList<String>();
            for (int i = 0; i < p.photos().size(); i++) {
                photoUrls.add("/t/" + code + "/photos/" + (++photoIndex));
            }
            points.add(new TrackingPageView.PointView(
                    (p.type().equals("PICKUP") ? "Lấy hàng" : "Giao hàng") + " · điểm " + p.seq(),
                    p.locationName(),
                    window(p.windowFrom(), p.windowTo()),
                    format(p.arrivedAt()),
                    format(p.completedAt()),
                    p.result() == null ? "Chưa thực hiện" : RESULT.getOrDefault(p.result(), "Đã xử lý"),
                    photoUrls));
        }
        TrackingPageView.PositionView view = null;
        if (order.showsVehiclePosition() && position.isPresent()) {
            var pos = position.get();
            view = new TrackingPageView.PositionView(
                    "https://www.google.com/maps?q=" + pos.lat() + "," + pos.lon(), format(pos.recordedAt()));
        }
        return new TrackingPageView(
                order.orderCode(),
                STATUS.getOrDefault(order.status(), "Đang xử lý"),
                order.finishedAt() != null,
                points,
                view);
    }

    private static @Nullable String window(@Nullable Instant from, @Nullable Instant to) {
        if (from == null && to == null) {
            return null;
        }
        if (from != null && to != null) {
            return format(from) + " – " + format(to);
        }
        return from != null ? "Từ " + format(from) : "Trước " + format(to);
    }

    private static @Nullable String format(@Nullable Instant instant) {
        return instant == null ? null : FORMAT.format(instant.atZone(VIETNAM));
    }
}
