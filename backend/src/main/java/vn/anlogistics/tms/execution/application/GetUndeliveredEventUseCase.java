package vn.anlogistics.tms.execution.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import vn.anlogistics.tms.dispatch.DispatchApi;
import vn.anlogistics.tms.execution.domain.BackfillPolicy;
import vn.anlogistics.tms.execution.domain.DriverUploadKeyPolicy;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.execution.infrastructure.UndeliveredEventStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.StorageUnavailableException;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Nội dung một sự kiện điện thoại không gửi được ({@code GET /undelivered-events/{id}}, Đ-62). */
@Service
public class GetUndeliveredEventUseCase {

    /** Mỗi ảnh là một lần hỏi kho ảnh; ứng dụng không gửi quá số này trong một thao tác. */
    private static final int MAX_PHOTOS = 30;

    private final CompanyContext context;
    private final UndeliveredEventStore store;
    private final DispatchApi dispatch;
    private final FileStorage storage;

    GetUndeliveredEventUseCase(
            CompanyContext context, UndeliveredEventStore store, DispatchApi dispatch, FileStorage storage) {
        this.context = context;
        this.store = store;
        this.dispatch = dispatch;
        this.storage = storage;
    }

    /**
     * @param checked đã hỏi được kho ảnh; nếu không thì chưa biết ảnh có ở đó không
     * @param uploaded tệp đã có trên kho ảnh
     * @param usableAsDocument dùng làm ảnh chứng từ của lần nhập bù được: đã tải lên, là JPEG, không phải chữ ký
     */
    public record UndeliveredPhoto(
            String key, ProofKind kind, boolean checked, boolean uploaded, boolean usableAsDocument) {}

    /** @param canEnter nhập bù được; nếu không thì chỉ còn cách bỏ qua kèm ghi chú */
    public record UndeliveredEventView(
            UUID id,
            @Nullable String type,
            @Nullable UUID tripId,
            @Nullable UUID stopId,
            @Nullable UUID stopTaskId,
            @Nullable Instant deviceTime,
            Instant receivedAt,
            String reasonCode,
            Map<String, Object> payload,
            List<UndeliveredPhoto> photos,
            boolean canEnter,
            String resolution,
            @Nullable String resolutionNote,
            long version) {}

    @RequiresPermission(Permission.TRIP_BACKFILL)
    public UndeliveredEventView handle(UUID id) {
        UUID companyId = context.requireCompanyId();
        var row = store.findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        UUID tripId = row.tripId();
        boolean canEnter = "OPEN".equals(row.resolution())
                && BackfillPolicy.allows(row.type())
                && tripId != null
                && dispatch.tripCrew(companyId, tripId).isPresent();
        return new UndeliveredEventView(
                row.id(),
                row.type(),
                tripId,
                row.stopId(),
                row.stopTaskId(),
                row.deviceTime(),
                row.receivedAt(),
                row.reasonCode(),
                row.payload(),
                photos(companyId, row.payload()),
                canEnter,
                row.resolution(),
                row.resolutionNote(),
                row.version());
    }

    private List<UndeliveredPhoto> photos(UUID companyId, Map<String, Object> payload) {
        var kinds = new LinkedHashMap<String, ProofKind>();
        collect(kinds, payload.get("photoKeys"), ProofKind.PHOTO);
        collect(kinds, payload.get("documentPhotoKeys"), ProofKind.DOCUMENT_PHOTO);
        collect(kinds, payload.get("odometerPhotoKey"), ProofKind.ODOMETER_PHOTO);
        collect(kinds, payload.get("signatureKey"), ProofKind.SIGNATURE);
        var photos = new ArrayList<UndeliveredPhoto>();
        boolean storageWorks = true;
        for (var entry : kinds.entrySet().stream().limit(MAX_PHOTOS).toList()) {
            String key = entry.getKey();
            ProofKind kind = entry.getValue();
            if (!DriverUploadKeyPolicy.isValidKeyForKind(companyId, key, kind)) {
                // khoá do điện thoại gửi: chỉ hỏi kho ảnh khi khoá thuộc đúng công ty
                photos.add(new UndeliveredPhoto(key, kind, true, false, false));
                continue;
            }
            var found = storageWorks ? find(key, kind) : Optional.<UndeliveredPhoto>empty();
            // kho ảnh hỏng thì thôi hỏi: văn phòng vẫn phải xem và bỏ qua được thao tác
            storageWorks = found.isPresent();
            photos.add(found.orElseGet(() -> new UndeliveredPhoto(key, kind, false, false, false)));
        }
        return List.copyOf(photos);
    }

    private static void collect(Map<String, ProofKind> kinds, @Nullable Object value, ProofKind kind) {
        for (Object key : value instanceof List<?> list ? list : value == null ? List.of() : List.of(value)) {
            if (key instanceof String text && !text.isBlank()) {
                kinds.putIfAbsent(text, kind);
            }
        }
    }

    /** @return rỗng khi kho ảnh không trả lời */
    private Optional<UndeliveredPhoto> find(String key, ProofKind kind) {
        Optional<FileStorage.ObjectMetadata> head;
        try {
            head = storage.headObject(FileStorage.Bucket.PROOFS, key);
        } catch (StorageUnavailableException ex) {
            return Optional.empty();
        }
        boolean uploaded = head.isPresent() && head.get().contentLength() > 0;
        boolean usable = uploaded
                && kind != ProofKind.SIGNATURE
                && head.get().contentLength() <= DriverUploadKeyPolicy.MAX_BYTES;
        return Optional.of(new UndeliveredPhoto(key, kind, true, uploaded, usable));
    }
}
