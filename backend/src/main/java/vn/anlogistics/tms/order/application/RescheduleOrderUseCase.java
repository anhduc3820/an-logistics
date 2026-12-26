package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.order.domain.FailureParty;
import vn.anlogistics.tms.order.domain.OrderLifecyclePolicy;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.order.OrderUpdated;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * ORD-03: hẹn lại điểm giao, hoặc điểm lấy đã thất bại (Đ-63) ({@code POST /orders/{id}/reschedule}). BR-05: tạo {@code OrderPoint} mới
 * {@code attempt_no + 1}, điểm cũ {@code FAILED} với {@code failure_party = CUSTOMER}.
 */
@Component
public class RescheduleOrderUseCase {

    public record Command(
            UUID orderId,
            UUID pointId,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo,
            @Nullable String reasonCode,
            @Nullable String reasonNote,
            long version) {}

    private final CompanyContext context;
    private final OrderStore store;
    private final OrderContentStore contentStore;
    private final SettingsApi settingsApi;
    private final OrderStatusRecalculator recalculator;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    RescheduleOrderUseCase(
            CompanyContext context,
            OrderStore store,
            OrderContentStore contentStore,
            SettingsApi settingsApi,
            OrderStatusRecalculator recalculator,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.contentStore = contentStore;
        this.settingsApi = settingsApi;
        this.recalculator = recalculator;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    @Transactional
    public OrderViews.OrderDetailView handle(Command cmd) {
        UUID companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var order = store.findByIdForUpdate(companyId, cmd.orderId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (store.isPeriodLocked(companyId, order.id())) {
            throw new BusinessRuleViolation(ErrorCode.PERIOD_CLOSED);
        }
        if (order.version() != cmd.version()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT);
        }
        String reasonCode = OrderSupport.requireReason(
                        settingsApi, companyId, "RESCHEDULE", cmd.reasonCode(), cmd.reasonNote())
                .code();
        if (!OrderLifecyclePolicy.canReschedule(order.status(), store.hasChildOrders(companyId, order.id()))) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }
        var points = contentStore.findPoints(companyId, order.id());
        var old = points.stream()
                .filter(p -> p.id().equals(cmd.pointId()))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation("pointId", "POINT_NOT_FOUND", "Điểm không thuộc đơn"))));
        int latestAttempt = points.stream()
                .filter(p -> p.seq() == old.seq())
                .mapToInt(OrderStore.OrderPointRow::attemptNo)
                .max()
                .orElse(old.attemptNo());
        boolean deliveryOpen = OrderSupport.latestAttempts(points).stream()
                .anyMatch(
                        p -> p.type() == OrderPointType.DELIVERY && !p.status().isFinished());
        boolean reschedulable = old.attemptNo() == latestAttempt
                && OrderLifecyclePolicy.canReschedulePoint(old.type(), old.status(), deliveryOpen);
        if (!reschedulable) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_STATE_TRANSITION);
        }

        // BR-02 trên khung giờ sau khi ghép giá trị mới với giá trị cũ
        Instant windowFrom = cmd.windowFrom() != null ? cmd.windowFrom() : old.windowFrom();
        Instant windowTo = cmd.windowTo() != null ? cmd.windowTo() : old.windowTo();
        if (windowFrom != null && windowTo != null && !windowFrom.isBefore(windowTo)) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "windowTo",
                            "INVALID_TIME_WINDOW",
                            "Thời điểm kết thúc khung giờ phải sau thời điểm bắt đầu")));
        }

        Instant now = Instant.now(clock);
        // BR-05: việc cũ FAILED do khách, không tính là giao thất bại do công ty
        // Điểm đã FAILED giữ nguyên bên gây ra (giao lại sau giao thất bại, BR-06)
        if (old.status() != OrderPointStatus.FAILED) {
            contentStore.markPointFailed(companyId, old.id(), FailureParty.CUSTOMER, now, actorId);
        }
        var next = new OrderStore.OrderPointRow(
                ids.newId(),
                order.id(),
                old.seq(),
                old.type(),
                (short) (old.attemptNo() + 1),
                old.id(),
                old.partyId(),
                old.locationId(),
                old.addressText(),
                old.lat(),
                old.lng(),
                old.contactName(),
                old.contactPhone(),
                windowFrom,
                windowTo,
                OrderPointStatus.UNPLANNED,
                null,
                null);
        contentStore.insertPoint(companyId, next, now, actorId);
        store.updateStatus(companyId, order.id(), order.status(), now, actorId); // luôn tăng version
        recalculator.recalculate(companyId, order.id());

        events.publishEvent(new OrderUpdated(
                ids.newId(),
                now,
                companyId,
                order.id(),
                reasonCode,
                order.code(),
                OrderSupport.pointInfos(contentStore.findPoints(companyId, order.id()))));
        var after = store.findById(companyId, order.id()).orElseThrow();
        events.publishEvent(new AuditRecord(
                companyId, "ORDER_RESCHEDULED", "Order", order.id(), order, after, reasonCode, cmd.reasonNote()));
        return OrderViews.OrderDetailView.of(
                after, contentStore.findPoints(companyId, order.id()), contentStore.findItems(companyId, order.id()));
    }
}
