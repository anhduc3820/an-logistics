package vn.anlogistics.tms.execution.application;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import vn.anlogistics.tms.execution.domain.AppVersionComparator;
import vn.anlogistics.tms.execution.domain.DriverUploadKeyPolicy;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Use case {@code POST /api/v1/driver/uploads} (DRV-05, DRV-07; tab 4, tab 5 § Ảnh và chữ ký, Đ-03, Đ-39): cấp URL
 * PUT ký sẵn lên bucket {@code proofs}, đúng khoá {@code proofs/{companyId}/{yyyy}/{mm}/{proofId}.{jpg|png}}, đúng
 * {@code Content-Type}, ≤ 2 MB, kèm SHA-256, hết hạn sau 15 phút.
 */
@Service
public class CreateDriverUploadUseCase {

    private static final Duration TTL = Duration.ofMinutes(15);

    private final FileStorage storage;
    private final SettingsApi settingsApi;

    public CreateDriverUploadUseCase(FileStorage storage, SettingsApi settingsApi) {
        this.storage = storage;
        this.settingsApi = settingsApi;
    }

    public record UploadCommand(String key, String contentType, long contentLength, String sha256) {}

    @RequiresPermission(Permission.DRIVER_SELF)
    public FileStorage.PresignedUpload execute(UploadCommand command, @Nullable String appVersionHeader, Actor actor) {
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

        var validated = DriverUploadKeyPolicy.validateUploadRequest(
                companyId, command.key(), command.contentType(), command.contentLength(), command.sha256());

        return storage.presignUpload(
                FileStorage.Bucket.PROOFS,
                validated.key(),
                validated.contentType(),
                validated.contentLength(),
                validated.sha256Base64(),
                TTL);
    }
}
