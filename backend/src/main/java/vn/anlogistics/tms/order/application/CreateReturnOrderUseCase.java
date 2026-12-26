package vn.anlogistics.tms.order.application;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-04: tạo đơn trả hàng ({@code POST /orders/{id}/return}). BR-06: bắt buộc lý do nhóm {@code FAILED} và ảnh. */
@Component
public class CreateReturnOrderUseCase {

    public record Command(
            UUID orderId,
            @Nullable String reasonCode,
            @Nullable String reasonNote,
            @Nullable List<String> photoKeys) {}

    private final CompanyContext context;
    private final OrderReturnService service;
    private final OrderContentStore contentStore;
    private final FileStorage storage;

    CreateReturnOrderUseCase(
            CompanyContext context, OrderReturnService service, OrderContentStore contentStore, FileStorage storage) {
        this.storage = storage;
        this.context = context;
        this.service = service;
        this.contentStore = contentStore;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public OrderViews.OrderDetailView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        requireOwnPhotos(companyId, cmd);
        var row =
                service.create(companyId, actorId, cmd.orderId(), cmd.reasonCode(), cmd.reasonNote(), cmd.photoKeys());
        return OrderViews.OrderDetailView.of(
                row, contentStore.findPoints(companyId, row.id()), contentStore.findItems(companyId, row.id()));
    }

    /** Đ-36: chỉ nhận ảnh đã tải lên cho chính đơn này; thiếu ảnh thì để {@code OrderReturnService} báo. */
    private void requireOwnPhotos(UUID companyId, Command cmd) {
        var keys = cmd.photoKeys();
        if (keys == null) {
            return;
        }
        String prefix = CreateOrderUploadUseCase.keyPrefix(companyId, cmd.orderId());
        if (keys.stream()
                .filter(k -> k != null && !k.isBlank())
                .anyMatch(k -> !k.startsWith(prefix) || !storage.exists(FileStorage.Bucket.PROOFS, k))) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("photoKeys", "INVALID", "Ảnh chưa được tải lên cho đơn này")));
        }
    }
}
