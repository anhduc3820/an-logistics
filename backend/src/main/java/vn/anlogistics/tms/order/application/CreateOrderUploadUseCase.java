package vn.anlogistics.tms.order.application;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.FileMagicValidator;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * Đ-36: URL ký sẵn để văn phòng tải ảnh thẳng lên S3 cho đơn trả hàng ({@code POST /orders/{id}/uploads}, BR-06). Ảnh
 * nằm dưới thư mục của đơn gốc, và đơn trả chỉ nhận khoá ở thư mục đó.
 */
@Component
public class CreateOrderUploadUseCase {

    private static final Duration TTL = Duration.ofMinutes(15);
    private static final Map<String, String> EXTENSIONS = Map.of("image/jpeg", ".jpg", "image/png", ".png");

    private final CompanyContext context;
    private final OrderStore store;
    private final FileStorage storage;
    private final IdGenerator ids;

    CreateOrderUploadUseCase(CompanyContext context, OrderStore store, FileStorage storage, IdGenerator ids) {
        this.context = context;
        this.store = store;
        this.storage = storage;
        this.ids = ids;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    public FileStorage.PresignedUpload handle(UUID orderId, String contentType, long contentLength) {
        UUID companyId = context.requireCompanyId();
        store.findById(companyId, orderId).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        String extension = EXTENSIONS.get(contentType);
        if (extension == null) {
            throw invalid("contentType", "UNSUPPORTED_FILE_TYPE", "Chỉ nhận ảnh JPEG hoặc PNG");
        }
        if (contentLength <= 0 || contentLength > FileMagicValidator.DEFAULT_MAX_BYTES) {
            throw invalid("contentLength", "FILE_TOO_LARGE", "Ảnh phải có dung lượng từ 1 byte đến 10 MB");
        }
        String key = keyPrefix(companyId, orderId) + ids.newId() + extension;
        return storage.presignUpload(FileStorage.Bucket.PROOFS, key, contentType, contentLength, TTL);
    }

    static String keyPrefix(UUID companyId, UUID orderId) {
        return "orders/" + companyId + "/" + orderId + "/";
    }

    private static BusinessRuleViolation invalid(String field, String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation(field, code, message)));
    }
}
