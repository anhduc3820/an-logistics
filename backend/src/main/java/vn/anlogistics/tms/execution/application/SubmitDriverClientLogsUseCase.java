package vn.anlogistics.tms.execution.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import vn.anlogistics.tms.execution.domain.AppVersionComparator;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Use case {@code POST /api/v1/driver/client-logs}: tiếp nhận tối đa 50 dòng log/lần, giới hạn 10 lần/phút/thiết bị;
 * chỉ ghi ra SLF4J (đã cắt ngắn, không ghi dữ liệu nhạy cảm), không lưu vào cơ sở dữ liệu (DRV-09, Đ-10).
 */
@Service
public class SubmitDriverClientLogsUseCase {

    private static final Logger log = LoggerFactory.getLogger(SubmitDriverClientLogsUseCase.class);
    public static final int MAX_ENTRIES = 50;
    private static final int MAX_MESSAGE_LEN = 500;

    private final ClientLogRateLimiter rateLimiter;
    private final SettingsApi settingsApi;
    private final Clock clock;

    public SubmitDriverClientLogsUseCase(ClientLogRateLimiter rateLimiter, SettingsApi settingsApi, Clock clock) {
        this.rateLimiter = rateLimiter;
        this.settingsApi = settingsApi;
        this.clock = clock;
    }

    public record LogEntry(
            String level,
            String code,
            String message,
            @Nullable Instant occurredAt,
            @Nullable String appVersion) {}

    public record SubmitCommand(UUID deviceId, List<LogEntry> entries) {}

    @RequiresPermission(Permission.DRIVER_SELF)
    public void execute(SubmitCommand command, @Nullable String appVersionHeader, Actor actor) {
        UUID companyId = actor.companyId();
        String minAppVersion = settingsApi.get(companyId, SettingKey.DRIVER_MIN_APP_VERSION);
        if (!AppVersionComparator.isSupported(appVersionHeader, minAppVersion)) {
            throw new BusinessRuleViolation(
                    ErrorCode.APP_VERSION_UNSUPPORTED,
                    List.of(new FieldViolation(
                            "X-App-Version",
                            "OUTDATED",
                            "Phiên bản ứng dụng đã cũ, cần cập nhật tối thiểu " + minAppVersion)));
        }

        if (command.entries().size() > MAX_ENTRIES) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "entries", "MAX_SIZE", "Tối đa " + MAX_ENTRIES + " dòng log mỗi lần gửi")));
        }

        Instant now = Instant.now(clock);
        if (!rateLimiter.tryAcquire(command.deviceId(), now)) {
            throw new BusinessRuleViolation(ErrorCode.RATE_LIMITED);
        }

        for (LogEntry entry : command.entries()) {
            String safeMessage = sanitize(entry.message());
            String version = entry.appVersion() != null ? entry.appVersion() : appVersionHeader;
            log.info(
                    "driver_client_log companyId={} userId={} deviceId={} level={} code={} appVersion={} occurredAt={} msg={}",
                    companyId,
                    actor.userId(),
                    command.deviceId(),
                    entry.level(),
                    entry.code(),
                    version,
                    entry.occurredAt(),
                    safeMessage);
        }
    }

    private static String sanitize(String raw) {
        String singleLine = raw.replace('\r', ' ').replace('\n', ' ').trim();
        if (singleLine.length() <= MAX_MESSAGE_LEN) {
            return singleLine;
        }
        return singleLine.substring(0, MAX_MESSAGE_LEN) + "...";
    }
}
