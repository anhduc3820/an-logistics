package vn.anlogistics.tms.notification.application;

import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** TRK-04: {@code GET /tracking-links?orderId=}: đường dẫn đang hiệu lực của đơn; chưa có thì 404 (Đ-47). */
@Component
public class GetTrackingLinkUseCase {

    private final CompanyContext context;
    private final TrackingLinks links;

    GetTrackingLinkUseCase(CompanyContext context, TrackingLinks links) {
        this.context = context;
        this.links = links;
    }

    @RequiresPermission(Permission.ORDER_READ)
    @Transactional(readOnly = true)
    public TrackingLinkView handle(UUID orderId) {
        return links.find(context.requireCompanyId(), orderId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
    }
}
