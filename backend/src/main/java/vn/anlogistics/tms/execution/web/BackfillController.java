package vn.anlogistics.tms.execution.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.execution.application.BackfillEventsUseCase;
import vn.anlogistics.tms.execution.application.CreateBackfillUploadUseCase;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Nhập bù thay tài xế (DSP-05, DSP-06, BR-18; tab 4 § Đơn hàng và điều phối, Đ-24). */
@RestController
@RequestMapping("/api/v1/trips/{id}")
class BackfillController {

    record BackfillEventRequest(
            @NotNull UUID eventId,
            @NotBlank String type,
            @Nullable UUID stopId,
            @Nullable UUID stopTaskId,
            @NotNull Instant deviceTime,
            @Nullable Map<String, Object> payload) {}

    record BackfillEventsRequest(
            @Nullable String reasonCode,
            @Nullable @Size(max = 500) String note,
            @NotNull @Size(max = 10) List<@NotBlank String> documentPhotoKeys,

            @NotEmpty @Size(max = DriverEventBatchEngine.MAX_BATCH_SIZE)
            List<@Valid BackfillEventRequest> events) {}

    record BackfillEventsResponse(List<DriverEventsController.DriverEventBatchItemResponse> results) {}

    record BackfillUploadRequest(
            @NotBlank String key,
            @NotBlank String contentType,
            long contentLength,
            @NotBlank String sha256) {}

    private final BackfillEventsUseCase backfill;
    private final CreateBackfillUploadUseCase createUpload;

    BackfillController(BackfillEventsUseCase backfill, CreateBackfillUploadUseCase createUpload) {
        this.backfill = backfill;
        this.createUpload = createUpload;
    }

    @PostMapping("/backfill-events")
    @UseCaseEndpoint(BackfillEventsUseCase.class)
    BackfillEventsResponse backfill(@PathVariable UUID id, @Valid @RequestBody BackfillEventsRequest body) {
        var events = body.events().stream()
                .map(e -> new DriverEventBatchEngine.IncomingEvent(
                        e.eventId(),
                        e.type(),
                        id,
                        e.stopId(),
                        e.stopTaskId(),
                        e.deviceTime(),
                        null,
                        null,
                        e.payload() == null ? Map.of() : e.payload()))
                .toList();
        var results = backfill.handle(new BackfillEventsUseCase.Command(
                id, body.reasonCode(), body.note(), body.documentPhotoKeys(), events));
        return new BackfillEventsResponse(results.stream()
                .map(r -> new DriverEventsController.DriverEventBatchItemResponse(
                        r.eventId(), r.result(), r.flags(), r.reasonCode()))
                .toList());
    }

    @PostMapping("/backfill-uploads")
    @UseCaseEndpoint(CreateBackfillUploadUseCase.class)
    FileStorage.PresignedUpload createUpload(@PathVariable UUID id, @Valid @RequestBody BackfillUploadRequest body) {
        return createUpload.handle(new CreateBackfillUploadUseCase.Command(
                id, body.key(), body.contentType(), body.contentLength(), body.sha256()));
    }
}
