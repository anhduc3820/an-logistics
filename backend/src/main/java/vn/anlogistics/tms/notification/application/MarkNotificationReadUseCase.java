package vn.anlogistics.tms.notification.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.notification.infrastructure.NotificationStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** Đánh dấu đã đọc ({@code POST /notifications/{id}/read}); thông báo của người khác trả 404. */
@Component
public class MarkNotificationReadUseCase {

    private final CompanyContext context;
    private final NotificationStore store;
    private final Clock clock;

    MarkNotificationReadUseCase(CompanyContext context, NotificationStore store, Clock clock) {
        this.context = context;
        this.store = store;
        this.clock = clock;
    }

    @AuthenticatedOnly
    @Transactional
    public NotificationView handle(UUID id) {
        UUID companyId = context.requireCompanyId();
        UUID userId = context.currentActor().map(Actor::userId).orElseThrow();
        store.markRead(companyId, userId, id, Instant.now(clock));
        return store.findById(companyId, userId, id)
                .map(NotificationView::of)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
    }
}
