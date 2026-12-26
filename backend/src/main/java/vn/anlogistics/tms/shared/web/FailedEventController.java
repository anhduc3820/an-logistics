package vn.anlogistics.tms.shared.web;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.shared.application.ListFailedEventsUseCase;
import vn.anlogistics.tms.shared.application.ReplayFailedEventUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Sự kiện hết lượt phát lại (tab 4 § Sự kiện nghiệp vụ, {@code docs/runbooks/deploy.md} § Sự kiện hết lượt phát lại). */
@RestController
@RequestMapping("/api/v1/system/failed-events")
class FailedEventController {

    private final ListFailedEventsUseCase list;
    private final ReplayFailedEventUseCase replay;

    FailedEventController(ListFailedEventsUseCase list, ReplayFailedEventUseCase replay) {
        this.list = list;
        this.replay = replay;
    }

    @GetMapping
    @UseCaseEndpoint(ListFailedEventsUseCase.class)
    ListFailedEventsUseCase.FailedEventsView list() {
        return list.handle();
    }

    @PostMapping("/{id}/replay")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @UseCaseEndpoint(ReplayFailedEventUseCase.class)
    void replay(@PathVariable UUID id) {
        replay.handle(id);
    }
}
