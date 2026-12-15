package vn.anlogistics.tms.identity.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.IdentityApi.PushChannel;
import vn.anlogistics.tms.identity.domain.ApnsToken;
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

/** Đăng ký thông báo đẩy của một thiết bị ({@code POST /driver/push-subscriptions}, PLT-03; kênh APNs: Đ-55). */
@Component
public class RegisterPushSubscriptionUseCase {

    /** @param channel {@code WEB_PUSH}: cần endpoint, p256dh, auth; {@code APNS}: cần apnsToken */
    public record Command(
            UUID deviceId,
            PushChannel channel,
            @Nullable String endpoint,
            @Nullable String p256dh,
            @Nullable String auth,
            @Nullable String apnsToken) {}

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
        Instant now = Instant.now(clock);
        if (command.channel() == PushChannel.APNS) {
            String token = command.apnsToken();
            if (token == null || !ApnsToken.isAcceptable(token)) {
                throw invalid("apnsToken", "APNS_TOKEN_INVALID", "Mã thiết bị APNs không hợp lệ");
            }
            store.replaceApns(ids.newId(), companyId, userId, command.deviceId(), token, now);
            return;
        }
        String endpoint = command.endpoint();
        if (endpoint == null || !PushEndpoint.isAcceptable(endpoint)) {
            throw invalid("endpoint", "ENDPOINT_INVALID", "Địa chỉ đăng ký đẩy không hợp lệ");
        }
        if (isBlank(command.p256dh()) || isBlank(command.auth())) {
            throw invalid("p256dh", "KEYS_REQUIRED", "Thiếu khoá đăng ký Web Push");
        }
        store.replace(
                ids.newId(), companyId, userId, command.deviceId(), endpoint, command.p256dh(), command.auth(), now);
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.isBlank();
    }

    private static BusinessRuleViolation invalid(String field, String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation(field, code, message)));
    }
}
