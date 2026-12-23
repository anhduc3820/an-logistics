package vn.anlogistics.tms.dispatch.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.dispatch.domain.WorkItemStatus;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/** Dữ liệu việc cần xử lý trả về cho {@code web/}. */
public final class WorkItemViews {

    public record WorkItemView(
            UUID id,
            String type,
            String severity,
            WorkItemStatus status,
            String title,
            @Nullable UUID tripId,
            @Nullable UUID stopId,
            @Nullable UUID orderId,
            @Nullable UUID assigneeUserId,
            Instant openedAt,
            @Nullable Instant closedAt,
            @Nullable String resolutionNote,
            @Nullable String sourceRefType,
            @Nullable UUID sourceRefId,
            long version) {}

    private WorkItemViews() {}

    static WorkItemView view(WorkItemStore.Row row) {
        return new WorkItemView(
                row.id(),
                row.type(),
                row.severity(),
                row.status(),
                row.title(),
                row.tripId(),
                row.stopId(),
                row.orderId(),
                row.assigneeUserId(),
                row.openedAt(),
                row.closedAt(),
                row.resolutionNote(),
                row.sourceRefType(),
                row.sourceRefId(),
                row.version());
    }

    /** Đọc việc chưa đóng đúng phiên bản người dùng đã thấy. */
    static WorkItemStore.Row requireActive(WorkItemStore store, UUID companyId, UUID id, long version) {
        var item = store.findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (item.version() != version) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        if (!item.status().isActive()) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        return item;
    }
}
