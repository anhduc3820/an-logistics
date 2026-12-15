package vn.anlogistics.tms.notification.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.notification.domain.EmailMask;
import vn.anlogistics.tms.notification.infrastructure.OutboundMessageStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-07: {@code GET /outbound-messages?orderId=}: lịch sử thông báo đã gửi cho khách của một đơn (Đ-47). */
@Component
public class ListOutboundMessagesUseCase {

    private final CompanyContext context;
    private final OutboundMessageStore store;

    ListOutboundMessagesUseCase(CompanyContext context, OutboundMessageStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.ORDER_READ)
    @Transactional(readOnly = true)
    public List<OutboundMessageView> handle(UUID orderId) {
        return store.listByOrder(context.requireCompanyId(), orderId).stream()
                .map(m -> new OutboundMessageView(
                        m.id(),
                        m.channel(),
                        m.channel().equals("EMAIL") ? EmailMask.mask(m.recipient()) : "***",
                        m.status(),
                        m.errorCode(),
                        m.sentAt(),
                        m.createdAt()))
                .toList();
    }
}
