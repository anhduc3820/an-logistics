package vn.anlogistics.tms.execution.web;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.execution.application.ProcessDriverEventsBatchUseCase;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.domain.DriverEventBatchResult;
import vn.anlogistics.tms.execution.domain.EventLocation;
import vn.anlogistics.tms.shared.ActorPrincipal;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.RequestIds;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Endpoint nhận lô sự kiện từ ứng dụng tài xế ({@code POST /api/v1/driver/events:batch}, Đ-02, Đ-03). */
@RestController
@RequestMapping("/api/v1/driver")
public class DriverEventsController {

    private final ProcessDriverEventsBatchUseCase processBatch;

    public DriverEventsController(ProcessDriverEventsBatchUseCase processBatch) {
        this.processBatch = processBatch;
    }

    public record DriverEventLocationInput(
            @NotNull Double lat,
            @NotNull Double lon,
            @Nullable Integer accuracyM) {}

    public record DriverEventItemRequest(
            @NotNull UUID eventId,
            @NotBlank String type,
            @Nullable UUID tripId,
            @Nullable UUID stopId,
            @Nullable UUID stopTaskId,
            @NotNull Instant deviceTime,
            @Nullable @Valid DriverEventLocationInput location,
            @Nullable String appVersion,
            @Nullable Map<String, Object> payload) {}

    public record DriverEventsBatchRequest(
            @NotNull UUID deviceId,

            @NotNull @Size(max = DriverEventBatchEngine.MAX_BATCH_SIZE)
            List<@Valid DriverEventItemRequest> events) {}

    public record DriverEventBatchItemResponse(
            UUID eventId,
            DriverEventBatchResult result,
            List<String> flags,
            @Nullable String reasonCode) {}

    public record DriverEventsBatchResponse(List<DriverEventBatchItemResponse> results, Instant serverTime) {}

    @PostMapping("/events:batch")
    @UseCaseEndpoint(ProcessDriverEventsBatchUseCase.class)
    @ApiResponse(
            responseCode = "200",
            description = "Kết quả xử lý từng sự kiện trong lô",
            content = @Content(schema = @Schema(implementation = DriverEventsBatchResponse.class)))
    @ApiResponse(
            responseCode = "426",
            description = "Phiên bản ứng dụng cũ (vẫn xử lý lô và trả results + serverTime theo Đ-03)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE))
    public ResponseEntity<?> submitBatch(
            @Valid @RequestBody DriverEventsBatchRequest request,
            @RequestHeader(value = "X-App-Version", required = false) @Nullable String appVersion,
            @AuthenticationPrincipal ActorPrincipal principal) {
        var incoming = request.events().stream()
                .map(e -> new DriverEventBatchEngine.IncomingEvent(
                        e.eventId(),
                        e.type(),
                        e.tripId(),
                        e.stopId(),
                        e.stopTaskId(),
                        e.deviceTime(),
                        e.location() != null
                                ? new EventLocation(
                                        e.location().lat(),
                                        e.location().lon(),
                                        e.location().accuracyM())
                                : null,
                        e.appVersion(),
                        e.payload() != null ? e.payload() : Map.of()))
                .toList();

        var batchResult = processBatch.execute(
                new ProcessDriverEventsBatchUseCase.BatchCommand(request.deviceId(), incoming),
                appVersion,
                principal.actor());

        var items = batchResult.results().stream()
                .map(r -> new DriverEventBatchItemResponse(r.eventId(), r.result(), r.flags(), r.reasonCode()))
                .toList();

        if (batchResult.upgradeRequired()) {
            var problem = ProblemDetail.forStatus(ErrorCode.APP_VERSION_UNSUPPORTED.status());
            problem.setType(ErrorCode.APP_VERSION_UNSUPPORTED.type());
            problem.setTitle(HttpStatus.UPGRADE_REQUIRED.getReasonPhrase());
            problem.setDetail("Phiên bản ứng dụng đã cũ, cần cập nhật tối thiểu " + batchResult.minAppVersion());
            problem.setProperty("code", ErrorCode.APP_VERSION_UNSUPPORTED.name());
            problem.setProperty("results", items);
            problem.setProperty("serverTime", batchResult.serverTime());
            String requestId = RequestIds.current();
            if (requestId != null) {
                problem.setProperty("requestId", requestId);
            }
            return ResponseEntity.status(ErrorCode.APP_VERSION_UNSUPPORTED.status())
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(problem);
        }

        return ResponseEntity.ok(new DriverEventsBatchResponse(items, batchResult.serverTime()));
    }
}
