package vn.anlogistics.tms.execution.application;

import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.DriverUploadKeyPolicy;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** URL ký sẵn để điều phối tải ảnh chứng từ nhập bù (BR-18, Đ-42); cùng quy tắc khoá với ảnh của tài xế. */
@Service
public class CreateBackfillUploadUseCase {

    private static final Duration TTL = Duration.ofMinutes(15);

    private final CompanyContext context;
    private final DispatchApi dispatch;
    private final FileStorage storage;

    CreateBackfillUploadUseCase(CompanyContext context, DispatchApi dispatch, FileStorage storage) {
        this.context = context;
        this.dispatch = dispatch;
        this.storage = storage;
    }

    public record Command(UUID tripId, String key, String contentType, long contentLength, String sha256) {}

    @RequiresPermission(Permission.TRIP_BACKFILL)
    public FileStorage.PresignedUpload handle(Command command) {
        UUID companyId = context.requireCompanyId();
        dispatch.tripCrew(companyId, command.tripId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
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
