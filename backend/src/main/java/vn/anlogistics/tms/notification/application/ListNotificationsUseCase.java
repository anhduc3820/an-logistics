package vn.anlogistics.tms.notification.application;

import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.notification.infrastructure.NotificationStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** Thông báo của chính người đang đăng nhập, mới nhất trước ({@code GET /notifications}). */
@Component
public class ListNotificationsUseCase {

    private final CompanyContext context;
    private final NotificationStore store;

    ListNotificationsUseCase(CompanyContext context, NotificationStore store) {
        this.context = context;
        this.store = store;
    }

    @AuthenticatedOnly
    @Transactional(readOnly = true)
    public PageResult<NotificationView> handle(boolean unreadOnly, int page, int size) {
        UUID companyId = context.requireCompanyId();
        UUID userId = context.currentActor().map(Actor::userId).orElseThrow();
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, 100);
        var items = store.find(companyId, userId, unreadOnly, safePage, safeSize).stream()
                .map(NotificationView::of)
                .toList();
        return new PageResult<>(items, safePage, safeSize, store.count(companyId, userId, unreadOnly));
    }
}
