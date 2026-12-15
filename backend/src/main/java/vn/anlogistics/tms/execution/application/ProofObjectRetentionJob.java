package vn.anlogistics.tms.execution.application;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.ProofRetentionPolicy;
import vn.anlogistics.tms.execution.infrastructure.ProofStore;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.security.SystemOnly;

/**
 * Việc dọn 03:00: xoá đối tượng S3 của ảnh quá hạn lưu (Đ-45, Đ-51). Hạn riêng của khách đã chép vào việc nên đọc qua
 * {@link DispatchApi}; trống thì dùng {@code retention.photo_months}. Dòng {@code execution.proofs} giữ nguyên, ảnh đã
 * xoá ghi ở {@code execution.proof_purges}. Ảnh lỗi khi xoá được thử lại đêm sau.
 */
@Component
class ProofObjectRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(ProofObjectRetentionJob.class);
    private static final int PAGE = 500;
    private static final int MAX_PAGES = 40;

    private final JdbcClient jdbc;
    private final SettingsApi settings;
    private final ProofStore proofs;
    private final DispatchApi dispatch;
    private final FileStorage storage;
    private final Clock clock;
    private final MeterRegistry meters;

    ProofObjectRetentionJob(
            JdbcClient jdbc,
            SettingsApi settings,
            ProofStore proofs,
            DispatchApi dispatch,
            FileStorage storage,
            Clock clock,
            MeterRegistry meters) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.proofs = proofs;
        this.dispatch = dispatch;
        this.storage = storage;
        this.clock = clock;
        this.meters = meters;
    }

    @SystemOnly
    @Scheduled(cron = "0 5 3 * * *", zone = "Asia/Ho_Chi_Minh")
    @SchedulerLock(name = "execution.proofObjectRetention", lockAtMostFor = "PT1H", lockAtLeastFor = "PT1M")
    void cleanup() {
        int deleted = 0;
        for (UUID company :
                jdbc.sql("select id from shared.companies").query(UUID.class).list()) {
            deleted += cleanupCompany(company);
        }
        meters.counter("tms.cleanup.runs", "job", "proof_objects").increment();
        log.info("Cleanup execution: proof objects deleted={}", deleted);
    }

    int cleanupCompany(UUID companyId) {
        Instant now = clock.instant();
        int defaultMonths = settings.get(companyId, SettingKey.RETENTION_PHOTO_MONTHS);
        var done = new HashSet<UUID>();
        int deleted = 0;

        // Hạn chung (hoặc hạn riêng dài hơn): quét ảnh quá hạn chung, bỏ ảnh của việc có hạn riêng chưa tới
        Instant cutoff = ProofRetentionPolicy.cutoff(now, defaultMonths);
        Instant afterAt = null;
        UUID afterId = null;
        for (int page = 0; page < MAX_PAGES; page++) {
            var batch = proofs.findUnpurgedCapturedBefore(companyId, cutoff, afterAt, afterId, PAGE);
            if (batch.isEmpty()) {
                break;
            }
            var overrides = dispatch.photoRetentionOverrides(
                    companyId,
                    batch.stream()
                            .map(ProofStore.PurgeCandidate::stopTaskId)
                            .filter(java.util.Objects::nonNull)
                            .distinct()
                            .toList());
            for (var candidate : batch) {
                Short override = candidate.stopTaskId() == null ? null : overrides.get(candidate.stopTaskId());
                if (ProofRetentionPolicy.isDue(candidate.capturedAt(), now, override, defaultMonths)
                        && purge(companyId, candidate, now)) {
                    done.add(candidate.id());
                    deleted++;
                }
            }
            var last = batch.getLast();
            afterAt = last.capturedAt();
            afterId = last.id();
            if (batch.size() < PAGE) {
                break;
            }
        }

        // Hạn riêng ngắn hơn hạn chung
        var shortTasks = dispatch.stopTasksPastShortRetention(companyId, defaultMonths, now, PAGE);
        for (var candidate : proofs.findUnpurgedByTasks(companyId, shortTasks.keySet())) {
            Short override = candidate.stopTaskId() == null ? null : shortTasks.get(candidate.stopTaskId());
            if (!done.contains(candidate.id())
                    && ProofRetentionPolicy.isDue(candidate.capturedAt(), now, override, defaultMonths)
                    && purge(companyId, candidate, now)) {
                deleted++;
            }
        }
        return deleted;
    }

    private boolean purge(UUID companyId, ProofStore.PurgeCandidate candidate, Instant now) {
        try {
            storage.deleteObject(FileStorage.Bucket.PROOFS, candidate.s3Key());
            proofs.markPurged(companyId, candidate.id(), now);
            return true;
        } catch (RuntimeException e) {
            // thử lại đêm sau; không ghi khoá S3 vào log vì có mã công ty và đường dẫn ảnh
            log.warn(
                    "Cleanup execution: cannot delete a proof object, retry next night ({})",
                    e.getClass().getSimpleName());
            return false;
        }
    }
}
