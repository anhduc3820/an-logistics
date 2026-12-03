package vn.anlogistics.tms.identity.application;

import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** PLT-01: đăng xuất phiên hiện tại và đánh dấu thu hồi trong {@code identity.user_sessions}. */
@Component
public class LogoutUseCase {

    private final UserSessionStore sessionStore;
    private final CompanyContext context;

    LogoutUseCase(UserSessionStore sessionStore, CompanyContext context) {
        this.sessionStore = sessionStore;
        this.context = context;
    }

    @AuthenticatedOnly
    @Transactional
    public void handle(String sessionPrimaryId) {
        UUID actorId = context.currentActor().map(a -> a.userId()).orElse(null);
        sessionStore.markLoggedOut(sessionPrimaryId, actorId);
    }
}
