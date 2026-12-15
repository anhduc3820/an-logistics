package vn.anlogistics.tms.notification.application;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.notification.domain.TrackedOrder;
import vn.anlogistics.tms.notification.domain.TrackingCode;
import vn.anlogistics.tms.notification.infrastructure.TrackedOrderStore;
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/**
 * Tìm đơn theo mã đường dẫn công khai. Mã sai, không tồn tại, hết hạn và đã thu hồi đều cho cùng một 404 (Đ-47). Giới
 * hạn tần suất theo IP trước, theo mã sau khi mã có thật.
 */
@Component
class TrackingLinkResolver {

    private final TrackingRateLimiter rateLimiter;
    private final TrackingLinkStore links;
    private final TrackedOrderStore orders;
    private final Clock clock;

    TrackingLinkResolver(
            TrackingRateLimiter rateLimiter, TrackingLinkStore links, TrackedOrderStore orders, Clock clock) {
        this.rateLimiter = rateLimiter;
        this.links = links;
        this.orders = orders;
        this.clock = clock;
    }

    TrackedOrder resolve(String code, String clientIp) {
        rateLimiter.checkIp(clientIp);
        if (!TrackingCode.isWellFormed(code)) {
            throw notFound();
        }
        var link = links.findActiveByCode(code, Instant.now(clock)).orElseThrow(TrackingLinkResolver::notFound);
        rateLimiter.checkCode(code);
        return orders.find(link.companyId(), link.orderId()).orElseThrow(TrackingLinkResolver::notFound);
    }

    private static BusinessRuleViolation notFound() {
        return new BusinessRuleViolation(ErrorCode.NOT_FOUND);
    }
}
