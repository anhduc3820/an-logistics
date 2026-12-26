package vn.anlogistics.tms.notification.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.notification.application.CreateTrackingLinkUseCase;
import vn.anlogistics.tms.notification.application.GetTrackingLinkUseCase;
import vn.anlogistics.tms.notification.application.RevokeTrackingLinkUseCase;
import vn.anlogistics.tms.notification.application.TrackingLinkView;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Đường dẫn theo dõi của đơn cho điều phối (TRK-04, tab 4 § Đơn hàng). */
@RestController
@RequestMapping("/api/v1/tracking-links")
class TrackingLinkController {

    record RevokeRequest(@NotNull Long version) {}

    private final GetTrackingLinkUseCase get;
    private final CreateTrackingLinkUseCase create;
    private final RevokeTrackingLinkUseCase revoke;

    TrackingLinkController(
            GetTrackingLinkUseCase get, CreateTrackingLinkUseCase create, RevokeTrackingLinkUseCase revoke) {
        this.get = get;
        this.create = create;
        this.revoke = revoke;
    }

    @GetMapping
    @UseCaseEndpoint(GetTrackingLinkUseCase.class)
    TrackingLinkView get(@RequestParam UUID orderId) {
        return get.handle(orderId);
    }

    @PostMapping
    @UseCaseEndpoint(CreateTrackingLinkUseCase.class)
    TrackingLinkView create(@RequestParam UUID orderId) {
        return create.handle(orderId);
    }

    @PostMapping("/{id}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @UseCaseEndpoint(RevokeTrackingLinkUseCase.class)
    void revoke(@PathVariable UUID id, @Valid @RequestBody RevokeRequest request) {
        revoke.handle(id, request.version());
    }
}
