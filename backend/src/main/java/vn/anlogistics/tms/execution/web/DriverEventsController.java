package vn.anlogistics.tms.execution.web;

import io.swagger.v3.oas.annotations.media.ArraySchema;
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
import vn.anlogistics.tms.execution.application.ReportUndeliveredEventsUseCase;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.execution.domain.DriverEventBatchResult;
import vn.anlogistics.tms.shared.ActorPrincipal;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.RequestIds;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Endpoint nhận lô sự kiện từ ứng dụng tài xế ({@code POST /api/v1/driver/events:batch}, Đ-02, Đ-03). */
@RestController
@RequestMapping("/api/v1/driver")
public class DriverEventsController {

    private final ProcessDriverEventsBatchUseCase processBatch;
    private final DriverEventItemReader itemReader;
    private final ReportUndeliveredEventsUseCase reportUndelivered;

    DriverEventsController(
            ProcessDriverEventsBatchUseCase processBatch,
            DriverEventItemReader itemReader,
            ReportUndeliveredEventsUseCase reportUndelivered) {
        this.processBatch = processBatch;
        this.itemReader = itemReader;
        this.reportUndelivered = reportUndelivered;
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

    /** Từng phần tử của {@code events} là {@link DriverEventItemRequest}, đọc riêng để một phần tử sai không hỏng cả lô. */
    public record DriverEventsBatchRequest(
            @NotNull UUID deviceId,

            @NotNull
            @Size(max = DriverEventBatchEngine.MAX_BATCH_SIZE)
            @ArraySchema(schema = @Schema(implementation = DriverEventItemRequest.class))
            List<@Nullable Object> events) {}

    public record DriverEventBatchItemResponse(
            UUID eventId,
            DriverEventBatchResult result,
            List<String> flags,
            @Nullable String reasonCode) {}

    public record DriverEventsBatchResponse(List<DriverEventBatchItemResponse> results, Instant serverTime) {}

    /** Chỉ {@code eventId} là bắt buộc; các trường khác sai dạng thì để trống, trường lạ bị bỏ (Đ-62). */
    public record UndeliverableEventRequest(
            @NotNull String eventId,
            @Nullable String type,
            @Nullable String tripId,
            @Nullable String stopId,
            @Nullable String stopTaskId,
            @Nullable String deviceTime,
            @Nullable String appVersion,
            @Nullable String reasonCode,
            @Nullable Map<String, Object> payload) {}

    /** Từng phần tử của {@code events} là {@link UndeliverableEventRequest}, đọc dễ dãi. */
    public record UndeliverableEventsRequest(
            @NotNull UUID deviceId,

            @NotNull
            @Size(max = DriverEventBatchEngine.MAX_BATCH_SIZE)
            @ArraySchema(schema = @Schema(implementation = UndeliverableEventRequest.class))
            List<@Nullable Object> events) {}

    /** @param accepted mã máy chủ đã giữ, đúng như điện thoại gửi; mã vắng mặt thì điện thoại phải giữ sự kiện */
    public record UndeliverableEventsResponse(List<String> accepted) {}

    /** Bàn giao sự kiện mà {@code events:batch} không xử lý được (Đ-62). Nhận cả ứng dụng cũ, không trả 426. */
    @PostMapping("/events/undeliverable")
    @UseCaseEndpoint(ReportUndeliveredEventsUseCase.class)
    public UndeliverableEventsResponse reportUndeliverable(
            @Valid @RequestBody UndeliverableEventsRequest request, @AuthenticationPrincipal ActorPrincipal principal) {
        return new UndeliverableEventsResponse(reportUndelivered.execute(
                new ReportUndeliveredEventsUseCase.Command(request.deviceId(), request.events()), principal.actor()));
    }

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
        var items = itemReader.read(request.events());

        var batchResult = processBatch.execute(
                new ProcessDriverEventsBatchUseCase.BatchCommand(request.deviceId(), items.valid(), items.invalid()),
                appVersion,
                principal.actor());

        var responses = batchResult.results().stream()
                .map(r -> new DriverEventBatchItemResponse(r.eventId(), r.result(), r.flags(), r.reasonCode()))
                .toList();

        if (batchResult.upgradeRequired()) {
            var problem = ProblemDetail.forStatus(ErrorCode.APP_VERSION_UNSUPPORTED.status());
            problem.setType(ErrorCode.APP_VERSION_UNSUPPORTED.type());
            problem.setTitle(HttpStatus.UPGRADE_REQUIRED.getReasonPhrase());
            problem.setDetail("Phiên bản ứng dụng đã cũ, cần cập nhật tối thiểu " + batchResult.minAppVersion());
            problem.setProperty("code", ErrorCode.APP_VERSION_UNSUPPORTED.name());
            problem.setProperty("results", responses);
            problem.setProperty("serverTime", batchResult.serverTime());
            String requestId = RequestIds.current();
            if (requestId != null) {
                problem.setProperty("requestId", requestId);
            }
            return ResponseEntity.status(ErrorCode.APP_VERSION_UNSUPPORTED.status())
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(problem);
        }

        return ResponseEntity.ok(new DriverEventsBatchResponse(responses, batchResult.serverTime()));
    }
}
