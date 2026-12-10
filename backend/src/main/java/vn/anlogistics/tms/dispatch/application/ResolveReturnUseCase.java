package vn.anlogistics.tms.dispatch.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Xử lý hàng còn trên xe ({@code POST /work-items/{id}/resolve-return}; ORD-04, BR-06, Đ-17). */
@Component
public class ResolveReturnUseCase {

    public enum Mode {
        ATTACH_TO_TRIP,
        REDELIVER,
        MANUAL
    }

    /** @param deliveryLocationId nơi giao trả khác nơi lấy của đơn gốc, chỉ dùng khi gắn vào chuyến */
    public record Command(
            UUID workItemId, Mode mode, @Nullable UUID deliveryLocationId, long version) {}

    private final CompanyContext context;
    private final WorkItemStore store;
    private final ReturnCargo cargo;
    private final OrderApi orders;
    private final MasterdataApi masterdata;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    ResolveReturnUseCase(
            CompanyContext context,
            WorkItemStore store,
            ReturnCargo cargo,
            OrderApi orders,
            MasterdataApi masterdata,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.cargo = cargo;
        this.orders = orders;
        this.masterdata = masterdata;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.WORKITEM_HANDLE)
    @Transactional
    public WorkItemViews.WorkItemView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var before = WorkItemViews.view(WorkItemViews.requireActive(store, companyId, cmd.workItemId(), cmd.version()));
        var item = store.findReturnContext(companyId, cmd.workItemId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION));
        var onBoard = cargo.cargoOf(companyId, item)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION));
        Instant now = Instant.now(clock);

        UUID returnOrderId = item.returnOrderId();
        UUID location = cmd.deliveryLocationId();
        if (location != null && !masterdata.locationExists(companyId, location)) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED);
        }
        // đổi cách sau khi hệ thống đã tự gắn: huỷ đơn trả tự tạo, điểm thêm vào bị bỏ (Đ-17)
        if (returnOrderId != null && (cmd.mode() != Mode.ATTACH_TO_TRIP || location != null)) {
            orders.cancelReturnOrder(companyId, returnOrderId, actorId);
            store.setReturnOrder(companyId, item.id(), null, now);
            returnOrderId = null;
        }
        String note = switch (cmd.mode()) {
            case ATTACH_TO_TRIP -> {
                if (returnOrderId == null) {
                    UUID created = cargo.attach(companyId, item, onBoard, cmd.deliveryLocationId(), actorId);
                    store.setReturnOrder(companyId, item.id(), created, now);
                }
                yield "Trả hàng trên chuyến đang chạy";
            }
            case REDELIVER -> {
                UUID pointId = onBoard.deliveryPointId();
                if (pointId == null) {
                    throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
                }
                orders.redeliver(companyId, onBoard.orderId(), pointId, actorId);
                yield "Giao lại";
            }
            case MANUAL -> "Tạo đơn trả thủ công";
        };

        if (!store.close(companyId, cmd.workItemId(), cmd.version(), note, now, actorId)) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        var after =
                WorkItemViews.view(store.findById(companyId, cmd.workItemId()).orElseThrow());
        events.publishEvent(new AuditRecord(
                companyId, "WORK_ITEM_RETURN_RESOLVED", "WorkItem", cmd.workItemId(), before, after, null, null));
        return after;
    }
}
