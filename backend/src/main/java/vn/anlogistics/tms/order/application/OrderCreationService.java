package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.order.application.CreateOrderUseCase.CreateOrderCommand;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.infrastructure.OrderContentStore;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CodeGenerator;
import vn.anlogistics.tms.shared.CodePrefix;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.events.order.OrderCreated;

/**
 * Lõi tạo đơn dùng chung cho {@code CreateOrderUseCase} (người dùng) và việc nền sinh đơn định kỳ (ORD-06, Đ-49).
 * Không tự mở giao dịch: chạy trong giao dịch của nơi gọi. Mọi kiểm tra BR-01/BR-02 chạy trước khi ghi dòng nào, nên
 * khi ném {@link BusinessRuleViolation} chưa có gì được ghi và nơi gọi có thể bắt lỗi rồi ghi tiếp trong cùng giao dịch.
 */
@Component
class OrderCreationService {

    private final OrderStore store;
    private final OrderContentStore contentStore;
    private final MasterdataApi masterdataApi;
    private final CodeGenerator codeGenerator;
    private final IdGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    OrderCreationService(
            OrderStore store,
            OrderContentStore contentStore,
            MasterdataApi masterdataApi,
            CodeGenerator codeGenerator,
            IdGenerator ids,
            Clock clock,
            ApplicationEventPublisher events) {
        this.store = store;
        this.contentStore = contentStore;
        this.masterdataApi = masterdataApi;
        this.codeGenerator = codeGenerator;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    /** @param actorId người tạo; {@code null} khi hệ thống tự sinh mà mẫu không có người tạo */
    OrderViews.OrderDetailView create(UUID companyId, @Nullable UUID actorId, CreateOrderCommand cmd) {
        if (cmd.type() == OrderType.RETURN) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "type", "USE_RETURN_ENDPOINT", "Đơn trả hàng tạo qua /orders/{id}/return")));
        }
        OrderSupport.requireActiveCustomer(masterdataApi, companyId, cmd.customerId());
        OrderSupport.validate(masterdataApi, companyId, cmd.customerId(), cmd.contractId(), cmd.points(), cmd.items());

        OrderSupport.requireNonNegative(
                "total.", cmd.totalWeightKg(), cmd.totalVolumeM3(), cmd.totalPackages(), cmd.totalPallets());

        var proofRules = masterdataApi.findCustomerProofRules(companyId, cmd.customerId());
        boolean paperworkRequired = proofRules
                .map(MasterdataApi.CustomerProofRules::paperworkRequired)
                .orElse(false);
        boolean paperworkReturnRequired = proofRules
                .map(MasterdataApi.CustomerProofRules::paperworkReturnRequired)
                .orElse(false);

        Instant now = Instant.now(clock);
        UUID orderId = ids.newId();
        String code = codeGenerator.next(companyId, CodePrefix.DH);

        var orderRow = new OrderStore.OrderRow(
                orderId,
                companyId,
                cmd.branchId(),
                code,
                cmd.type(),
                cmd.customerId(),
                cmd.contractId(),
                cmd.customerRef(),
                cmd.sourceChannel(),
                cmd.requestedBy(),
                cmd.requestedAt(),
                cmd.requiredVehicleTypeId(),
                cmd.requiredBodyType(),
                cmd.cargoDescription(),
                cmd.totalWeightKg(),
                cmd.totalVolumeM3(),
                cmd.totalPackages(),
                cmd.totalPallets(),
                paperworkRequired,
                paperworkReturnRequired,
                OrderStatus.UNASSIGNED,
                null,
                null,
                null,
                null,
                false,
                cmd.notes(),
                now,
                now,
                0L);
        var pointRows = OrderSupport.pointRows(ids, orderId, cmd.points());
        var itemRows = OrderSupport.itemRows(ids, orderId, cmd.items());

        store.insertOrder(orderRow, actorId);
        contentStore.insertPoints(companyId, pointRows, now, actorId);
        contentStore.insertItems(companyId, itemRows, now, actorId);

        events.publishEvent(new OrderCreated(
                ids.newId(),
                now,
                companyId,
                orderId,
                code,
                cmd.type().name(),
                cmd.customerId(),
                paperworkRequired,
                paperworkReturnRequired,
                OrderSupport.pointInfos(pointRows)));
        events.publishEvent(new AuditRecord(companyId, "ORDER_CREATED", "Order", orderId, null, orderRow, null, null));
        return OrderViews.OrderDetailView.of(orderRow, pointRows, itemRows);
    }
}
