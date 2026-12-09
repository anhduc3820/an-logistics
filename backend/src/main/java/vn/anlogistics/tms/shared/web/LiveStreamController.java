package vn.anlogistics.tms.shared.web;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vn.anlogistics.tms.shared.application.OpenLiveStreamUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** {@code GET /api/v1/stream}: Server-Sent Events cho màn hình điều phối và bản đồ (TRK-01, DSP-03; ADR-12). */
@RestController
@RequestMapping("/api/v1/stream")
class LiveStreamController {

    private final OpenLiveStreamUseCase openLiveStream;

    LiveStreamController(OpenLiveStreamUseCase openLiveStream) {
        this.openLiveStream = openLiveStream;
    }

    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @UseCaseEndpoint(OpenLiveStreamUseCase.class)
    SseEmitter stream() {
        return openLiveStream.handle();
    }
}
