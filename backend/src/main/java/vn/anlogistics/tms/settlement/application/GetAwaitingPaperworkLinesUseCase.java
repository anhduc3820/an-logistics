package vn.anlogistics.tms.settlement.application;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-01: danh sách dòng bảng kê chưa xếp kỳ vì chờ chứng từ gốc ({@code PAPERWORK_RECEIVED}, Đ-43). */
@Component
public class GetAwaitingPaperworkLinesUseCase {

    private final CompanyContext context;
    private final StatementStore store;
    private final MasterdataApi masterdata;

    GetAwaitingPaperworkLinesUseCase(CompanyContext context, StatementStore store, MasterdataApi masterdata) {
        this.context = context;
        this.store = store;
        this.masterdata = masterdata;
    }

    @RequiresPermission(Permission.STATEMENT_READ)
    @Transactional(readOnly = true)
    public List<SettlementViews.LineView> handle(@Nullable UUID customerId) {
        UUID companyId = context.requireCompanyId();
        return store.listAwaitingPaperworkLines(companyId, customerId).stream()
                .map(l -> SettlementViews.toLineView(l, masterdata))
                .toList();
    }
}
