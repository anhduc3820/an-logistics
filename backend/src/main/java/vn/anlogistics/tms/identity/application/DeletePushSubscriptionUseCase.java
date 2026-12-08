package vn.anlogistics.tms.identity.application;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.infrastructure.PushSubscriptionStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Huỷ đăng ký thông báo đẩy của chính mình ({@code DELETE /driver/push-subscriptions}). */
@Component
public class DeletePushSubscriptionUseCase {

    private final CompanyContext context;
    private final PushSubscriptionStore store;

    DeletePushSubscriptionUseCase(CompanyContext context, PushSubscriptionStore store) {
        this.context = context;
        this.store = store;
    }

    @RequiresPermission(Permission.DRIVER_SELF)
    @Transactional
    public void handle(@Nullable UUID deviceId) {
        UUID companyId = context.requireCompanyId();
        UUID userId = context.currentActor().map(Actor::userId).orElseThrow();
        store.deleteOfUser(companyId, userId, deviceId);
    }
}
