package vn.anlogistics.tms.notification.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.shared.security.PublicEndpoint;
import vn.anlogistics.tms.tracking.TrackingApi;

/**
 * TRK-04: {@code GET /t/{code}} (ngoài {@code /api}). Trả HTML của đúng một đơn; vị trí xe chỉ hiện khi điểm kế tiếp
 * của chuyến là của đơn này (Đ-47). Mã sai, hết hạn, thu hồi đều 404; giới hạn 30 lần/phút/IP và /mã.
 */
@Component
public class GetTrackingPageUseCase {

    private final TrackingLinkResolver resolver;
    private final TrackingApi tracking;
    private final TrackingPageRenderer renderer;

    GetTrackingPageUseCase(TrackingLinkResolver resolver, TrackingApi tracking, TrackingPageRenderer renderer) {
        this.resolver = resolver;
        this.tracking = tracking;
        this.renderer = renderer;
    }

    @PublicEndpoint
    @Transactional(readOnly = true)
    public String handle(String code, String clientIp) {
        var order = resolver.resolve(code, clientIp);
        var position = order.showsVehiclePosition() && order.vehicleId() != null
                ? tracking.latestPosition(order.companyId(), order.vehicleId())
                : java.util.Optional.<TrackingApi.VehiclePosition>empty();
        return renderer.render(TrackingPageAssembler.assemble(order, position, code));
    }
}
