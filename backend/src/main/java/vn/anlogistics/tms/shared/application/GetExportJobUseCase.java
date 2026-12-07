package vn.anlogistics.tms.shared.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;
import vn.anlogistics.tms.shared.security.PermissionChecker;

/**
 * {@code GET /exports/{id}}: trạng thái việc xuất file; khi xong trả URL ký sẵn 1 giờ (Đ-26). Chỉ người tạo việc hoặc
 * người có quyền xuất tương ứng xem được; người khác nhận 404 (Đ-29).
 */
@Component
public class GetExportJobUseCase {

    public static final Duration URL_TTL = Duration.ofHours(1);

    public record ExportJobView(
            UUID id,
            String kind,
            String status,
            @Nullable String downloadUrl,
            @Nullable Instant expiresAt,
            @Nullable String errorCode,
            Instant createdAt,
            @Nullable Instant finishedAt) {}

    private final CompanyContext context;
    private final ExportJobStore store;
    private final FileStorage storage;
    private final PermissionChecker permissions;
    private final Clock clock;

    GetExportJobUseCase(
            CompanyContext context,
            ExportJobStore store,
            FileStorage storage,
            PermissionChecker permissions,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.storage = storage;
        this.permissions = permissions;
        this.clock = clock;
    }

    @AuthenticatedOnly
    @Transactional(readOnly = true)
    public ExportJobView handle(UUID id) {
        var actor = context.currentActor().orElseThrow();
        var job = store.find(context.requireCompanyId(), id)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        if (!canView(actor, job)) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of());
        }
        String url = null;
        Instant expiresAt = null;
        if (job.status() == ExportJobStore.Status.DONE && job.s3Key() != null) {
            var download = storage.presignDownload(FileStorage.Bucket.EXPORTS, job.s3Key(), URL_TTL);
            url = download.url();
            expiresAt = download.expiresAt();
        }
        return new ExportJobView(
                job.id(),
                job.kind().name(),
                job.status().name(),
                url,
                expiresAt,
                job.errorCode(),
                job.createdAt(),
                job.finishedAt());
    }

    private boolean canView(Actor actor, ExportJobStore.ExportJob job) {
        if (actor.userId() != null && actor.userId().equals(job.createdBy())) {
            return true;
        }
        var permission = job.kind().requiredPermission();
        return permission != null && permissions.isAllowed(actor, permission);
    }
}
