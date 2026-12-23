package vn.anlogistics.tms.execution.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.execution.application.GetUndeliveredEventUseCase;
import vn.anlogistics.tms.execution.application.ResolveUndeliveredEventUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Văn phòng xem và xử lý sự kiện điện thoại không gửi được (tab 4 § Đơn hàng và điều phối, Đ-62). */
@RestController
@RequestMapping("/api/v1/undelivered-events/{id}")
class UndeliveredEventController {

    record ResolveUndeliveredEventRequest(
            @NotNull ResolveUndeliveredEventUseCase.Resolution resolution,
            @Nullable @Size(max = 500) String note,
            @NotNull Long version) {}

    private final GetUndeliveredEventUseCase get;
    private final ResolveUndeliveredEventUseCase resolve;

    UndeliveredEventController(GetUndeliveredEventUseCase get, ResolveUndeliveredEventUseCase resolve) {
        this.get = get;
        this.resolve = resolve;
    }

    @GetMapping
    @UseCaseEndpoint(GetUndeliveredEventUseCase.class)
    GetUndeliveredEventUseCase.UndeliveredEventView undeliveredEvent(@PathVariable UUID id) {
        return get.handle(id);
    }

    @PostMapping("/resolve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @UseCaseEndpoint(ResolveUndeliveredEventUseCase.class)
    void resolveUndelivered(@PathVariable UUID id, @Valid @RequestBody ResolveUndeliveredEventRequest body) {
        resolve.handle(new ResolveUndeliveredEventUseCase.Command(id, body.resolution(), body.note(), body.version()));
    }
}
