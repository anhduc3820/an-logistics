package vn.anlogistics.tms.settlement.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settlement.domain.PhotoLinkCode;
import vn.anlogistics.tms.settlement.infrastructure.PhotoLinkStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.security.PublicEndpoint;

/**
 * RPT-01: {@code GET /p/{code}} (ngoài {@code /api}). Trả URL S3 ký sẵn 5 phút; mã sai, không tồn tại và hết hạn đều
 * cho cùng một 404 (Đ-25). Giới hạn 30 lần/phút/IP. Không ghi URL ký sẵn vào log.
 */
@Component
public class ResolvePhotoLinkUseCase {

    static final Duration SIGNED_URL_TTL = Duration.ofMinutes(5);

    private final PhotoLinkRateLimiter rateLimiter;
    private final PhotoLinkStore store;
    private final FileStorage storage;
    private final Clock clock;

    ResolvePhotoLinkUseCase(PhotoLinkRateLimiter rateLimiter, PhotoLinkStore store, FileStorage storage, Clock clock) {
        this.rateLimiter = rateLimiter;
        this.store = store;
        this.storage = storage;
        this.clock = clock;
    }

    @PublicEndpoint
    public String handle(String code, String clientIp) {
        rateLimiter.checkOrThrow(clientIp);
        Optional<String> key =
                PhotoLinkCode.isWellFormed(code) ? store.findActiveKey(code, Instant.now(clock)) : Optional.empty();
        String s3Key = key.orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        return storage.presignDownload(FileStorage.Bucket.PROOFS, s3Key, SIGNED_URL_TTL)
                .url();
    }
}
