package vn.anlogistics.tms.dispatch.application;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.dispatch.domain.CorrectionStatus;
import vn.anlogistics.tms.dispatch.infrastructure.CorrectionStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** BR-22, Đ-43d: danh sách lần sửa số liệu ({@code GET /corrections?status=}). */
@Component
public class ListCorrectionsUseCase {

    private final CompanyContext context;
    private final CorrectionStore corrections;

    ListCorrectionsUseCase(CompanyContext context, CorrectionStore corrections) {
        this.context = context;
        this.corrections = corrections;
    }

    @RequiresPermission(Permission.EDIT_APPROVE)
    @Transactional(readOnly = true)
    public PageResult<CorrectionViews.CorrectionView> handle(
            @Nullable CorrectionStatus status, @Nullable UUID tripId, int page, int size) {
        UUID companyId = context.requireCompanyId();
        var rows = corrections.list(companyId, status, tripId, page, size);
        return new PageResult<>(
                rows.items().stream().map(CorrectionViews.CorrectionView::of).toList(),
                rows.page(),
                rows.size(),
                rows.total());
    }
}
