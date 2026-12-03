package vn.anlogistics.tms.identity.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-01: thu hồi một phiên cụ thể theo thiết bị ({@code POST /users/{id}/sessions/{sessionId}/revoke}). */
@Component
public class RevokeSingleSessionUseCase {

    private final PolicyWrite write;
    private final UserAdminStore userStore;
    private final UserSessionStore sessionStore;
    private final ApplicationEventPublisher events;

    RevokeSingleSessionUseCase(
            PolicyWrite write,
            UserAdminStore userStore,
            UserSessionStore sessionStore,
            ApplicationEventPublisher events) {
        this.write = write;
        this.userStore = userStore;
        this.sessionStore = sessionStore;
        this.events = events;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    @Transactional
    public void handle(UUID userId, String sessionPrimaryId) {
        var caller = write.caller();
        userStore
                .findById(caller.companyId(), userId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        boolean revoked = sessionStore.revokeSingle(caller.companyId(), userId, sessionPrimaryId, caller.userId());
        if (!revoked) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of());
        }
        events.publishEvent(new AuditRecord(
                caller.companyId(),
                "SESSION_REVOKED",
                "User",
                userId,
                null,
                Map.of("sessionId", sessionPrimaryId),
                null,
                null));
    }
}
