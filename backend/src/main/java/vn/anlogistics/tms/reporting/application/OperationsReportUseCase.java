package vn.anlogistics.tms.reporting.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.reporting.domain.GroupBy;
import vn.anlogistics.tms.reporting.domain.ReportPeriod;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-03: {@code GET /reports/operations}. */
@Component
public class OperationsReportUseCase {

    private final CompanyContext context;
    private final ReportReader reader;
    private final Clock clock;
    private final SettingsApi settings;

    OperationsReportUseCase(CompanyContext context, ReportReader reader, Clock clock, SettingsApi settings) {
        this.settings = settings;
        this.context = context;
        this.reader = reader;
        this.clock = clock;
    }

    @RequiresPermission(Permission.REPORT_READ)
    @Transactional(readOnly = true)
    public ReportViews.OperationsReport handle(@Nullable LocalDate from, @Nullable LocalDate to, GroupBy groupBy) {
        var cutoff = settings.get(context.requireCompanyId(), SettingKey.BUSINESS_DAY_CUTOFF_TIME);
        var today = BusinessTime.businessDate(clock.instant(), LocalTime.parse(cutoff));
        return reader.operations(context.requireCompanyId(), ReportPeriod.of(from, to, today), groupBy);
    }
}
