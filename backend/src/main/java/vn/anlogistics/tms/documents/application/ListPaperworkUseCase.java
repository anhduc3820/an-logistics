package vn.anlogistics.tms.documents.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.documents.domain.PaperworkFilter;
import vn.anlogistics.tms.documents.domain.PaperworkStatus;
import vn.anlogistics.tms.documents.infrastructure.PaperworkStore;
import vn.anlogistics.tms.order.OrderApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Đơn còn nợ chứng từ gốc ({@code GET /paperwork}, DOC-01), cũ trước. */
@Service
public class ListPaperworkUseCase {

    private static final Instant EARLIEST = Instant.parse("0001-01-01T00:00:00Z");
    private static final Instant LATEST = Instant.parse("9999-12-31T23:59:59Z");

    /**
     * @param orderCode một phần mã đơn
     * @param from tạo từ thời điểm này (gồm cả)
     * @param to tạo trước thời điểm này (không gồm)
     */
    public record Query(
            @Nullable PaperworkStatus status,
            @Nullable UUID driverId,
            @Nullable UUID customerId,
            @Nullable String orderCode,
            @Nullable Instant from,
            @Nullable Instant to) {}

    private final CompanyContext context;
    private final PaperworkStore store;
    private final OrderApi orders;

    ListPaperworkUseCase(CompanyContext context, PaperworkStore store, OrderApi orders) {
        this.context = context;
        this.store = store;
        this.orders = orders;
    }

    @RequiresPermission(Permission.PAPERWORK_READ)
    @Transactional(readOnly = true)
    public PageResult<PaperworkViews.PaperworkView> handle(Query query, int page, int size) {
        UUID companyId = context.requireCompanyId();
        requireSupported("from", query.from());
        requireSupported("to", query.to());
        var code = query.orderCode() == null ? "" : query.orderCode().trim();
        List<UUID> orderIds = code.isEmpty() ? null : orders.orderIdsByCode(companyId, code);
        if (orderIds != null && orderIds.isEmpty()) {
            return new PageResult<>(List.of(), page, size, 0);
        }
        var filter = new PaperworkFilter(
                query.status(), query.driverId(), query.customerId(), orderIds, query.from(), query.to());
        var rows = store.list(companyId, filter, page, size);
        var codes = orders
                .dispatchViews(
                        companyId,
                        rows.stream().map(PaperworkStore.Row::orderId).toList())
                .stream()
                .collect(Collectors.toMap(OrderApi.DispatchOrder::id, OrderApi.DispatchOrder::code));
        return new PageResult<>(
                rows.stream()
                        .map(r -> PaperworkViews.view(r, codes.get(r.orderId())))
                        .toList(),
                page,
                size,
                store.count(companyId, filter));
    }

    /** Thời điểm ngoài năm 1…9999 làm PostgreSQL ném lỗi (500): báo 422 từ trước. */
    private static void requireSupported(String field, @Nullable Instant time) {
        if (time != null && (time.isBefore(EARLIEST) || time.isAfter(LATEST))) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            field, "OUT_OF_RANGE", "Thời điểm phải trong khoảng năm 1 đến năm 9999")));
        }
    }
}
