package vn.anlogistics.tms.identity.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.domain.PushEndpoint;
import vn.anlogistics.tms.identity.infrastructure.PushSubscriptionStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Đăng ký thông báo đẩy của một thiết bị ({@code POST /driver/push-subscriptions}, PLT-03). */
@Component
public class RegisterPushSubscriptionUseCase {

    public record Command(UUID deviceId, String endpoint, String p256dh, String auth) {}

    private final CompanyContext context;
    private final PushSubscriptionStore store;
    private final IdGenerator ids;
    private final Clock clock;

    RegisterPushSubscriptionUseCase(CompanyContext context, PushSubscriptionStore store, IdGenerator ids, Clock clock) {
        this.context = context;
        this.store = store;
        this.ids = ids;
        this.clock = clock;
    }

    @RequiresPermission(Permission.DRIVER_SELF)
    @Transactional
    public void handle(Command command) {
        UUID companyId = context.requireCompanyId();
        UUID userId = context.currentActor().map(Actor::userId).orElseThrow();
        if (!PushEndpoint.isAcceptable(command.endpoint())) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("endpoint", "ENDPOINT_INVALID", "Địa chỉ đăng ký đẩy không hợp lệ")));
        }
        store.replace(
                ids.newId(),
                companyId,
                userId,
                command.deviceId(),
                command.endpoint(),
                command.p256dh(),
                command.auth(),
                Instant.now(clock));
    }
}
