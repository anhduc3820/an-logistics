package vn.anlogistics.tms.dispatch.application;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.CorrectionPolicy;
import vn.anlogistics.tms.dispatch.domain.CorrectionStatus;
import vn.anlogistics.tms.dispatch.infrastructure.CorrectionStore;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** BR-22, Đ-43d: danh sách lần sửa số liệu ({@code GET /corrections?status=}). */
@Component
public class ListCorrectionsUseCase {

    private final CompanyContext context;
    private final CorrectionStore corrections;
    private final TripStore trips;
    private final CorrectionEvaluator evaluator;

    ListCorrectionsUseCase(
            CompanyContext context, CorrectionStore corrections, TripStore trips, CorrectionEvaluator evaluator) {
        this.context = context;
        this.corrections = corrections;
        this.trips = trips;
        this.evaluator = evaluator;
    }

    @RequiresPermission(Permission.EDIT_APPROVE)
    @Transactional(readOnly = true)
    public PageResult<CorrectionViews.CorrectionView> handle(
            @Nullable CorrectionStatus status, @Nullable UUID tripId, int page, int size) {
        UUID companyId = context.requireCompanyId();
        var rows = corrections.list(companyId, status, tripId, page, size);
        return new PageResult<>(
                rows.items().stream()
                        .map(row -> CorrectionViews.CorrectionView.of(row, pendingEvaluation(companyId, row)))
                        .toList(),
                rows.page(),
                rows.size(),
                rows.total());
    }

    /** Người duyệt cần thấy mức cộng dồn; số liệu đã đổi đến mức không còn hợp lệ thì để trống, lúc duyệt sẽ bị chặn. */
    private CorrectionPolicy.@Nullable Evaluation pendingEvaluation(UUID companyId, CorrectionStore.Row row) {
        if (row.status() != CorrectionStatus.PENDING_APPROVAL) {
            return null;
        }
        var trip = trips.findById(companyId, row.tripId());
        if (trip.isEmpty()) {
            return null;
        }
        try {
            return evaluator.evaluate(companyId, trip.get(), row.stopId(), row.field(), row.newValue());
        } catch (BusinessRuleViolation e) {
            return null;
        }
    }
}
