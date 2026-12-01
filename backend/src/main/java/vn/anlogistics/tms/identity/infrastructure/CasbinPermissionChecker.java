package vn.anlogistics.tms.identity.infrastructure;

import org.casbin.jcasbin.main.SyncedEnforcer;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.PermissionChecker;

/** {@code enforce(userId, companyId, permission)} (tab 7 § Quyền, báo cáo công nghệ § 3). */
@Component
class CasbinPermissionChecker implements PermissionChecker {

    private final SyncedEnforcer enforcer;

    // nhận PolicyReloader để chính sách chắc chắn đã nạp trước lần kiểm đầu tiên
    CasbinPermissionChecker(SyncedEnforcer enforcer, PolicyReloader loaded) {
        this.enforcer = enforcer;
    }

    @Override
    public boolean isAllowed(Actor actor, Permission permission) {
        // chỉ truyền UUID: Casbin coi chủ thể trùng mã vai trò là có quyền của vai trò; SYSTEM không có vai trò
        if (actor.isSystem() || actor.userId() == null || actor.companyId() == null) {
            return false;
        }
        return enforcer.enforce(actor.userId().toString(), actor.companyId().toString(), permission.code());
    }
}
