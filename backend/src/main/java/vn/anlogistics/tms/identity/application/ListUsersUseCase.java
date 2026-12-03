package vn.anlogistics.tms.identity.application;

import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-01: danh sách tài khoản trong công ty ({@code GET /users}). */
@Component
public class ListUsersUseCase {

    public record UserView(
            UUID id,
            String phone,
            String fullName,
            String status,
            boolean mustChangePassword,
            Set<String> roles,
            Set<UUID> branchIds,
            long version) {}

    private final CompanyContext context;
    private final UserAdminStore store;
    private final CasbinRuleStore rules;

    ListUsersUseCase(CompanyContext context, UserAdminStore store, CasbinRuleStore rules) {
        this.context = context;
        this.store = store;
        this.rules = rules;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    public PageResult<UserView> handle(@Nullable String search, @Nullable String status, int page, int size) {
        var companyId = context.requireCompanyId();
        var result = store.list(companyId, search, status, page, size);
        var items = result.items().stream()
                .map(u -> new UserView(
                        u.id(),
                        u.phone(),
                        u.fullName(),
                        u.status(),
                        u.mustChangePassword(),
                        rules.rolesOfUser(companyId, u.id()),
                        store.branchesOfUser(companyId, u.id()),
                        u.version()))
                .toList();
        return new PageResult<>(items, result.page(), result.size(), result.total());
    }
}
