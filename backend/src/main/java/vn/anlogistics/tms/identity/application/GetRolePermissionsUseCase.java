package vn.anlogistics.tms.identity.application;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.infrastructure.CasbinRuleStore;
import vn.anlogistics.tms.identity.infrastructure.RoleDirectory;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-02: đọc tập quyền hiện tại của một vai trò ({@code GET /roles/{id}/permissions}). */
@Component
public class GetRolePermissionsUseCase {

    public record RolePermissionsView(UUID roleId, String code, String name, Set<String> permissions, long version) {}

    private final CompanyContext context;
    private final RoleDirectory directory;
    private final CasbinRuleStore rules;

    GetRolePermissionsUseCase(CompanyContext context, RoleDirectory directory, CasbinRuleStore rules) {
        this.context = context;
        this.directory = directory;
        this.rules = rules;
    }

    @RequiresPermission(Permission.USER_MANAGE)
    public RolePermissionsView handle(UUID roleId) {
        var companyId = context.requireCompanyId();
        var role = directory
                .findRole(companyId, roleId)
                .filter(r -> r.archivedAt() == null)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        var perms = rules.permissionsOfRole(companyId, role.code());
        return new RolePermissionsView(role.id(), role.code(), role.name(), perms, role.version());
    }
}
