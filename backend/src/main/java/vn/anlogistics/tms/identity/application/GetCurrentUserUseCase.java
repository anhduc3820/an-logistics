package vn.anlogistics.tms.identity.application;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.UserAuthStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** PLT-02: thông tin người dùng hiện tại, vai trò và quyền hiệu lực từ Casbin ({@code GET /me}). */
@Component
public class GetCurrentUserUseCase {

    public record CurrentUser(
            UUID id,
            UUID companyId,
            String fullName,
            String phone,
            boolean mustChangePassword,
            Set<String> roles,
            Set<String> permissions) {}

    private final CompanyContext context;
    private final UserAuthStore authStore;
    private final CasbinRuleStore rules;

    GetCurrentUserUseCase(CompanyContext context, UserAuthStore authStore, CasbinRuleStore rules) {
        this.context = context;
        this.authStore = authStore;
        this.rules = rules;
    }

    @AuthenticatedOnly
    public CurrentUser handle() {
        var actor = context.currentActor()
                .filter(a -> a.userId() != null && a.companyId() != null)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.UNAUTHENTICATED, List.of()));
        var user = authStore
                .findById(actor.companyId(), actor.userId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.UNAUTHENTICATED, List.of()));
        var roles = rules.rolesOfUser(actor.companyId(), actor.userId());
        var permissions = authStore.implicitPermissions(actor.companyId(), actor.userId());
        return new CurrentUser(
                user.id(),
                user.companyId(),
                user.fullName(),
                user.phone(),
                user.mustChangePassword(),
                roles,
                permissions);
    }
}
