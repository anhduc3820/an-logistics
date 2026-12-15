package vn.anlogistics.tms.identity.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.identity.IdentityApi.PushChannel;
import vn.anlogistics.tms.identity.application.DeletePushSubscriptionUseCase;
import vn.anlogistics.tms.identity.application.RegisterPushSubscriptionUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** PLT-03: đăng ký thông báo đẩy của ứng dụng tài xế (tab 4 § Dành cho tài xế). */
@RestController
@RequestMapping("/api/v1/driver/push-subscriptions")
class DriverPushController {

    private final RegisterPushSubscriptionUseCase register;
    private final DeletePushSubscriptionUseCase delete;

    DriverPushController(RegisterPushSubscriptionUseCase register, DeletePushSubscriptionUseCase delete) {
        this.register = register;
        this.delete = delete;
    }

    /**
     * @param channel bỏ trống là {@code WEB_PUSH}: cần {@code endpoint}, {@code p256dh}, {@code auth}; {@code APNS}
     *     (vỏ iOS, Đ-55): cần {@code apnsToken}. Thiếu trường của kênh trả 422 từ use case.
     */
    record PushSubscriptionRequest(
            @NotNull UUID deviceId,
            @Nullable PushChannel channel,
            @Nullable @Size(max = 2048) String endpoint,
            @Nullable @Size(max = 255) String p256dh,
            @Nullable @Size(max = 255) String auth,
            @Nullable @Size(max = 255) String apnsToken) {}

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @UseCaseEndpoint(RegisterPushSubscriptionUseCase.class)
    void register(@Valid @RequestBody PushSubscriptionRequest body) {
        register.handle(new RegisterPushSubscriptionUseCase.Command(
                body.deviceId(),
                body.channel() == null ? PushChannel.WEB_PUSH : body.channel(),
                body.endpoint(),
                body.p256dh(),
                body.auth(),
                body.apnsToken()));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @UseCaseEndpoint(DeletePushSubscriptionUseCase.class)
    void delete(@RequestParam(required = false) @Nullable UUID deviceId) {
        delete.handle(deviceId);
    }
}
