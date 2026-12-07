package vn.anlogistics.tms.order.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.order.application.CancelOrderUseCase;
import vn.anlogistics.tms.order.application.CreateOrderUploadUseCase;
import vn.anlogistics.tms.order.application.CreateOrderUseCase;
import vn.anlogistics.tms.order.application.CreateReturnOrderUseCase;
import vn.anlogistics.tms.order.application.ExportOrdersUseCase;
import vn.anlogistics.tms.order.application.GetOrderUseCase;
import vn.anlogistics.tms.order.application.OrderViews;
import vn.anlogistics.tms.order.application.RescheduleOrderUseCase;
import vn.anlogistics.tms.order.application.SearchOrdersUseCase;
import vn.anlogistics.tms.order.application.SplitOrderUseCase;
import vn.anlogistics.tms.order.application.UpdateOrderUseCase;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** ORD-01…ORD-05: đơn hàng (tab 4 § Đơn hàng và điều phối). */
@RestController
@RequestMapping("/api/v1/orders")
class OrderController {

    private final CreateOrderUseCase createOrder;
    private final UpdateOrderUseCase updateOrder;
    private final GetOrderUseCase getOrder;
    private final SearchOrdersUseCase searchOrders;
    private final ExportOrdersUseCase exportOrders;
    private final CancelOrderUseCase cancelOrder;
    private final RescheduleOrderUseCase rescheduleOrder;
    private final SplitOrderUseCase splitOrder;
    private final CreateReturnOrderUseCase createReturnOrder;
    private final CreateOrderUploadUseCase createUpload;

    OrderController(
            CreateOrderUseCase createOrder,
            UpdateOrderUseCase updateOrder,
            GetOrderUseCase getOrder,
            SearchOrdersUseCase searchOrders,
            ExportOrdersUseCase exportOrders,
            CancelOrderUseCase cancelOrder,
            RescheduleOrderUseCase rescheduleOrder,
            SplitOrderUseCase splitOrder,
            CreateReturnOrderUseCase createReturnOrder,
            CreateOrderUploadUseCase createUpload) {
        this.createOrder = createOrder;
        this.updateOrder = updateOrder;
        this.getOrder = getOrder;
        this.searchOrders = searchOrders;
        this.exportOrders = exportOrders;
        this.cancelOrder = cancelOrder;
        this.rescheduleOrder = rescheduleOrder;
        this.splitOrder = splitOrder;
        this.createReturnOrder = createReturnOrder;
        this.createUpload = createUpload;
    }

    @GetMapping
    @UseCaseEndpoint(SearchOrdersUseCase.class)
    PageResult<OrderViews.OrderSummaryView> search(
            @RequestParam(required = false) @Nullable String q,
            @RequestParam(required = false) @Nullable OrderStatus status,
            @RequestParam(required = false) @Nullable UUID customerId,
            @RequestParam(required = false) @Nullable UUID branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) @Nullable
                    Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) @Nullable
                    Instant toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(defaultValue = "createdAt,desc") @Pattern(regexp = "(createdAt|code),(asc|desc)")
                    String sort) {
        return searchOrders.handle(q, status, customerId, branchId, fromDate, toDate, page, size, sort);
    }

    @GetMapping("/export")
    @UseCaseEndpoint(ExportOrdersUseCase.class)
    OrderDtos.ExportOrdersView export(
            @RequestParam(required = false) @Nullable String q,
            @RequestParam(required = false) @Nullable OrderStatus status,
            @RequestParam(required = false) @Nullable UUID customerId,
            @RequestParam(required = false) @Nullable UUID branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) @Nullable
                    Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) @Nullable
                    Instant toDate) {
        var result = exportOrders.handle(q, status, customerId, branchId, fromDate, toDate);
        return new OrderDtos.ExportOrdersView(result.jobId(), result.status());
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetOrderUseCase.class)
    OrderViews.OrderDetailView get(@PathVariable UUID id) {
        return getOrder.handle(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateOrderUseCase.class)
    OrderViews.OrderDetailView create(@Valid @RequestBody OrderDtos.CreateOrderRequest body) {
        var cmd = new CreateOrderUseCase.CreateOrderCommand(
                body.branchId(),
                body.type(),
                body.customerId(),
                body.contractId(),
                body.customerRef(),
                body.sourceChannel(),
                body.requestedBy(),
                body.requestedAt(),
                body.requiredVehicleTypeId(),
                body.requiredBodyType(),
                body.cargoDescription(),
                body.totalWeightKg(),
                body.totalVolumeM3(),
                body.totalPackages(),
                body.totalPallets(),
                body.notes(),
                body.points().stream().map(OrderDtos.OrderPointRequest::toInput).toList(),
                items(body.items()));
        return createOrder.handle(cmd);
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateOrderUseCase.class)
    OrderViews.OrderDetailView update(@PathVariable UUID id, @Valid @RequestBody OrderDtos.UpdateOrderRequest body) {
        var cmd = new UpdateOrderUseCase.UpdateOrderCommand(
                id,
                body.branchId(),
                body.contractId(),
                body.customerRef(),
                body.sourceChannel(),
                body.requestedBy(),
                body.requestedAt(),
                body.requiredVehicleTypeId(),
                body.requiredBodyType(),
                body.cargoDescription(),
                body.totalWeightKg(),
                body.totalVolumeM3(),
                body.totalPackages(),
                body.totalPallets(),
                body.notes(),
                body.points().stream().map(OrderDtos.OrderPointRequest::toInput).toList(),
                items(body.items()),
                body.reasonCode(),
                body.reasonNote(),
                body.version());
        return updateOrder.handle(cmd);
    }

    @PostMapping("/{id}/cancel")
    @UseCaseEndpoint(CancelOrderUseCase.class)
    OrderViews.OrderDetailView cancel(@PathVariable UUID id, @Valid @RequestBody OrderDtos.CancelOrderRequest body) {
        return cancelOrder.handle(
                new CancelOrderUseCase.Command(id, body.reasonCode(), body.reasonNote(), body.version()));
    }

    @PostMapping("/{id}/reschedule")
    @UseCaseEndpoint(RescheduleOrderUseCase.class)
    OrderViews.OrderDetailView reschedule(
            @PathVariable UUID id, @Valid @RequestBody OrderDtos.RescheduleOrderRequest body) {
        return rescheduleOrder.handle(new RescheduleOrderUseCase.Command(
                id,
                body.pointId(),
                body.windowFrom(),
                body.windowTo(),
                body.reasonCode(),
                body.reasonNote(),
                body.version()));
    }

    @PostMapping("/{id}/split")
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(SplitOrderUseCase.class)
    List<OrderViews.OrderSummaryView> split(
            @PathVariable UUID id, @Valid @RequestBody OrderDtos.SplitOrderRequest body) {
        var children = body.children().stream()
                .map(c -> new SplitOrderUseCase.ChildInput(
                        c.weightKg(), c.volumeM3(), c.packages(), c.pallets(), c.notes()))
                .toList();
        return splitOrder.handle(new SplitOrderUseCase.Command(id, children));
    }

    @PostMapping("/{id}/uploads")
    @UseCaseEndpoint(CreateOrderUploadUseCase.class)
    OrderDtos.OrderUploadView upload(@PathVariable UUID id, @Valid @RequestBody OrderDtos.OrderUploadRequest body) {
        var upload = createUpload.handle(id, body.contentType(), body.contentLength());
        return new OrderDtos.OrderUploadView(upload.key(), upload.url(), upload.headers(), upload.expiresAt());
    }

    @PostMapping("/{id}/return")
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateReturnOrderUseCase.class)
    OrderViews.OrderDetailView createReturn(
            @PathVariable UUID id, @Valid @RequestBody OrderDtos.ReturnOrderRequest body) {
        return createReturnOrder.handle(
                new CreateReturnOrderUseCase.Command(id, body.reasonCode(), body.reasonNote(), body.photoKeys()));
    }

    private static List<CreateOrderUseCase.ItemInput> items(@Nullable List<OrderDtos.OrderItemRequest> items) {
        return items == null
                ? List.of()
                : items.stream().map(OrderDtos.OrderItemRequest::toInput).toList();
    }
}
