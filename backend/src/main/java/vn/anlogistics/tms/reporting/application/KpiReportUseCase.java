package vn.anlogistics.tms.reporting.application;

import java.time.Clock;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.reporting.domain.ReportPeriod;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-03: {@code GET /reports/kpis}. */
@Component
public class KpiReportUseCase {

    private final CompanyContext context;
    private final ReportReader reader;
    private final Clock clock;

    KpiReportUseCase(CompanyContext context, ReportReader reader, Clock clock) {
        this.context = context;
        this.reader = reader;
        this.clock = clock;
    }

    @RequiresPermission(Permission.REPORT_READ)
    @Transactional(readOnly = true)
    public ReportViews.KpiReport handle(@Nullable LocalDate from, @Nullable LocalDate to) {
        var today = LocalDate.now(clock.withZone(BusinessTime.BUSINESS_ZONE));
        return reader.kpis(context.requireCompanyId(), ReportPeriod.of(from, to, today));
    }
}
