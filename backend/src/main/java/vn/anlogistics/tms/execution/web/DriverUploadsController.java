package vn.anlogistics.tms.execution.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.execution.application.CreateDriverUploadUseCase;
import vn.anlogistics.tms.shared.ActorPrincipal;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Endpoint cấp URL ký sẵn cho tài xế tải ảnh bằng chứng và chữ ký lên S3 ({@code POST /api/v1/driver/uploads}). */
@RestController
@RequestMapping("/api/v1/driver")
public class DriverUploadsController {

    private final CreateDriverUploadUseCase createUpload;

    public DriverUploadsController(CreateDriverUploadUseCase createUpload) {
        this.createUpload = createUpload;
    }

    public record DriverUploadRequest(
            @NotBlank String key,
            @NotBlank String contentType,
            long contentLength,
            @NotBlank String sha256) {}

    @PostMapping("/uploads")
    @UseCaseEndpoint(CreateDriverUploadUseCase.class)
    public FileStorage.PresignedUpload createDriverUpload(
            @Valid @RequestBody DriverUploadRequest request,
            @RequestHeader(value = "X-App-Version", required = false) @Nullable String appVersion,
            @AuthenticationPrincipal ActorPrincipal principal) {
        return createUpload.execute(
                new CreateDriverUploadUseCase.UploadCommand(
                        request.key(), request.contentType(), request.contentLength(), request.sha256()),
                appVersion,
                principal.actor());
    }
}
