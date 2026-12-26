package vn.anlogistics.tms.identity.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.domain.ClientType;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.identity.infrastructure.UserSessionStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-01: danh sách phiên theo thiết bị của một tài khoản ({@code GET /users/{id}/sessions}). */
@Component
public class ListUserSessionsUseCase {

    /** @param id SHA-256 của mã phiên: đủ để thu hồi, không dùng để đăng nhập được (Đ-72) */
    public record SessionView(
            String id,
            ClientType client,
            @Nullable UUID deviceId,
            @Nullable String deviceName,
            @Nullable String ip,
            @Nullable String userAgent,
            Instant createdAt,
            Instant lastSeenAt,
            @Nullable Instant revokedAt) {}

    private final CompanyContext context;
    private final UserAdminStore userStore;
    private final UserSessionStore sessionStore;

    ListUserSessionsUseCase(CompanyContext context, UserAdminStore userStore, UserSessionStore sessionStore) {
        this.context = context;
        this.userStore = userStore;
        this.sessionStore = sessionStore;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    public List<SessionView> handle(UUID userId) {
        var companyId = context.requireCompanyId();
        userStore
                .findById(companyId, userId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        return sessionStore.listByUser(companyId, userId).stream()
                .map(s -> new SessionView(
                        s.sessionHash(),
                        s.client(),
                        s.deviceId(),
                        s.deviceName(),
                        s.ip(),
                        s.userAgent(),
                        s.createdAt(),
                        s.lastSeenAt(),
                        s.revokedAt()))
                .toList();
    }
}
