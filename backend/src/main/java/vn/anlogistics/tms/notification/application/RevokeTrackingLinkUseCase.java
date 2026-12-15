package vn.anlogistics.tms.notification.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** TRK-04: {@code POST /tracking-links/{id}/revoke}: thu hồi đường dẫn, từ đó trang trả 404 (Đ-47, BR-30). */
@Component
public class RevokeTrackingLinkUseCase {

    private final CompanyContext context;
    private final TrackingLinkStore store;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    RevokeTrackingLinkUseCase(
            CompanyContext context, TrackingLinkStore store, ApplicationEventPublisher events, Clock clock) {
        this.context = context;
        this.store = store;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public void handle(UUID id, long version) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var link = store.findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (store.revoke(companyId, id, version, actorId, Instant.now(clock)) == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        events.publishEvent(new AuditRecord(
                companyId,
                "TRACKING_LINK_REVOKED",
                "TrackingLink",
                id,
                java.util.Map.of("orderId", link.orderId().toString(), "revoked", false),
                java.util.Map.of("orderId", link.orderId().toString(), "revoked", true),
                null,
                null));
    }
}
