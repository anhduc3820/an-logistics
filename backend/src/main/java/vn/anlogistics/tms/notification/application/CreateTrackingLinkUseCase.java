package vn.anlogistics.tms.notification.application;

import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * TRK-04: {@code POST /tracking-links?orderId=}: lấy hoặc tạo đường dẫn theo dõi của đơn; gọi lại trả cùng đường dẫn
 * (idempotent theo đơn). Đơn không có bản chiếu (tạo trước khi tính năng chạy) trả 404.
 */
@Component
public class CreateTrackingLinkUseCase {

    private final CompanyContext context;
    private final TrackingLinks links;

    CreateTrackingLinkUseCase(CompanyContext context, TrackingLinks links) {
        this.context = context;
        this.links = links;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public TrackingLinkView handle(UUID orderId) {
        UUID actorId = context.currentActor().map(Actor::userId).orElse(null);
        return links.getOrCreate(context.requireCompanyId(), orderId, actorId);
    }
}
