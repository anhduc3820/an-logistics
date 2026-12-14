package vn.anlogistics.tms.execution.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.execution.application.GetDriverBootstrapUseCase;
import vn.anlogistics.tms.execution.application.SubmitDriverClientLogsUseCase;
import vn.anlogistics.tms.shared.ActorPrincipal;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Endpoint khởi động ứng dụng tài xế ({@code /driver/bootstrap}) và tiếp nhận log ({@code /driver/client-logs}). */
@RestController
@RequestMapping("/api/v1/driver")
public class DriverBootstrapController {

    private final GetDriverBootstrapUseCase getBootstrap;
    private final SubmitDriverClientLogsUseCase submitClientLogs;

    public DriverBootstrapController(
            GetDriverBootstrapUseCase getBootstrap, SubmitDriverClientLogsUseCase submitClientLogs) {
        this.getBootstrap = getBootstrap;
        this.submitClientLogs = submitClientLogs;
    }

    public record DriverOpenShiftView(UUID id, Instant startedAt, Instant lastActivityAt) {}

    public record DriverBootstrapSettingsView(
            int syncPendingWarnMin,
            String driverMinAppVersion,
            String sosHotline,
            int driverHistoryDays,
            int shiftAutoCloseIdleH) {}

    public record DriverBootstrapReasonCodeView(
            UUID id,
            String groupCode,
            String code,
            String label,
            boolean requiresPhoto,
            boolean requiresNote,
            int sortOrder) {}

    public record DriverBootstrapConsentView(
            boolean active,
            @Nullable String policyVersion,
            @Nullable Instant grantedAt,
            @Nullable Instant withdrawnAt) {}

    public record DriverBootstrapResponse(
            @Nullable DriverOpenShiftView openShift,
            DriverBootstrapSettingsView settings,
            List<DriverBootstrapReasonCodeView> reasonCodes,
            DriverBootstrapConsentView consent,
            Instant serverTime,
            @Nullable String vapidPublicKey) {}

    public record DriverClientLogEntryRequest(
            @NotBlank String level,
            @NotBlank String code,
            @NotBlank String message,
            @Nullable Instant occurredAt,
            @Nullable String appVersion) {}

    public record DriverClientLogsRequest(
            @NotNull UUID deviceId,

            @NotNull @Size(max = SubmitDriverClientLogsUseCase.MAX_ENTRIES)
            List<@Valid DriverClientLogEntryRequest> entries) {}

    @GetMapping("/bootstrap")
    @UseCaseEndpoint(GetDriverBootstrapUseCase.class)
    public DriverBootstrapResponse bootstrap(
            @RequestHeader(value = "X-App-Version", required = false) @Nullable String appVersion,
            @AuthenticationPrincipal ActorPrincipal principal) {
        var result = getBootstrap.execute(appVersion, principal.actor());
        return new DriverBootstrapResponse(
                result.openShift() != null
                        ? new DriverOpenShiftView(
                                result.openShift().id(),
                                result.openShift().startedAt(),
                                result.openShift().lastActivityAt())
                        : null,
                new DriverBootstrapSettingsView(
                        result.settings().syncPendingWarnMin(),
                        result.settings().driverMinAppVersion(),
                        result.settings().sosHotline(),
                        result.settings().driverHistoryDays(),
                        result.settings().shiftAutoCloseIdleH()),
                result.reasonCodes().stream()
                        .map(rc -> new DriverBootstrapReasonCodeView(
                                rc.id(),
                                rc.groupCode(),
                                rc.code(),
                                rc.label(),
                                rc.requiresPhoto(),
                                rc.requiresNote(),
                                rc.sortOrder()))
                        .toList(),
                new DriverBootstrapConsentView(
                        result.consent().active(),
                        result.consent().policyVersion(),
                        result.consent().grantedAt(),
                        result.consent().withdrawnAt()),
                result.serverTime(),
                result.vapidPublicKey());
    }

    @PostMapping("/client-logs")
    @UseCaseEndpoint(SubmitDriverClientLogsUseCase.class)
    public ResponseEntity<Void> submitClientLogs(
            @Valid @RequestBody DriverClientLogsRequest request,
            @RequestHeader(value = "X-App-Version", required = false) @Nullable String appVersion,
            @AuthenticationPrincipal ActorPrincipal principal) {
        var entries = request.entries().stream()
                .map(e -> new SubmitDriverClientLogsUseCase.LogEntry(
                        e.level(), e.code(), e.message(), e.occurredAt(), e.appVersion()))
                .toList();
        submitClientLogs.execute(
                new SubmitDriverClientLogsUseCase.SubmitCommand(request.deviceId(), entries),
                appVersion,
                principal.actor());
        return ResponseEntity.accepted().build();
    }
}
