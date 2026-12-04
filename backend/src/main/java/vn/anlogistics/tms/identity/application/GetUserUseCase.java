package vn.anlogistics.tms.identity.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-01: chi tiết một tài khoản ({@code GET /users/{id}}). */
@Component
public class GetUserUseCase {

    private final CompanyContext context;
    private final UserAdminStore store;
    private final CasbinRuleStore rules;

    GetUserUseCase(CompanyContext context, UserAdminStore store, CasbinRuleStore rules) {
        this.context = context;
        this.store = store;
        this.rules = rules;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    public ListUsersUseCase.UserView handle(UUID userId) {
        var companyId = context.requireCompanyId();
        var u = store.findById(companyId, userId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        return new ListUsersUseCase.UserView(
                u.id(),
                u.phone(),
                u.fullName(),
                u.status(),
                u.mustChangePassword(),
                rules.rolesOfUser(companyId, u.id()),
                store.branchesOfUser(companyId, u.id()),
                u.version());
    }
}
