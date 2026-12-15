package vn.anlogistics.tms.notification.application;

import java.time.Duration;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.security.PublicEndpoint;

/**
 * TRK-04: {@code GET /t/{code}/photos/{n}}. Trả URL S3 ký sẵn 5 phút của ảnh thứ {@code n} (từ 1) trong các ảnh giao
 * hàng của đơn; chỉ ảnh {@code PHOTO} của chính đơn này (Đ-47). Không ghi URL ký sẵn vào log.
 */
@Component
public class ResolveTrackingPhotoUseCase {

    static final Duration SIGNED_URL_TTL = Duration.ofMinutes(5);

    private final TrackingLinkResolver resolver;
    private final FileStorage storage;

    ResolveTrackingPhotoUseCase(TrackingLinkResolver resolver, FileStorage storage) {
        this.resolver = resolver;
        this.storage = storage;
    }

    @PublicEndpoint
    @Transactional(readOnly = true)
    public String handle(String code, int index, String clientIp) {
        var photos = resolver.resolve(code, clientIp).allPhotos();
        if (index < 1 || index > photos.size()) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }
        return storage.presignDownload(
                        FileStorage.Bucket.PROOFS, photos.get(index - 1).s3Key(), SIGNED_URL_TTL)
                .url();
    }
}
