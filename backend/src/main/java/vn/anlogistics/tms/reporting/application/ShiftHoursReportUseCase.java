package vn.anlogistics.tms.reporting.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.reporting.domain.ReportPeriod;
import vn.anlogistics.tms.reporting.domain.ShiftHours;
import vn.anlogistics.tms.reporting.infrastructure.ReportQueries;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** RPT-03: {@code GET /reports/shift-hours}, giờ ca theo tài xế cho HCNS đối chiếu chấm công (Đ-48 điểm 6). */
@Component
public class ShiftHoursReportUseCase {

    private final CompanyContext context;
    private final ReportQueries queries;
    private final Clock clock;
    private final SettingsApi settings;

    ShiftHoursReportUseCase(CompanyContext context, ReportQueries queries, Clock clock, SettingsApi settings) {
        this.context = context;
        this.queries = queries;
        this.clock = clock;
        this.settings = settings;
    }

    @RequiresPermission(Permission.REPORT_READ)
    @Transactional(readOnly = true)
    public ReportViews.ShiftHoursReport handle(@Nullable LocalDate from, @Nullable LocalDate to) {
        var companyId = context.requireCompanyId();
        var cutoff = LocalTime.parse(settings.get(companyId, SettingKey.BUSINESS_DAY_CUTOFF_TIME));
        var period = ReportPeriod.of(from, to, BusinessTime.businessDate(clock.instant(), cutoff));
        var types = shiftTypes(settings.get(companyId, SettingKey.SHIFT_TYPES));
        return assemble(period, queries.shifts(companyId, period), types);
    }

    static List<ShiftHours.ShiftType> shiftTypes(List<Map<String, Object>> raw) {
        return raw.stream()
                .map(m -> new ShiftHours.ShiftType(
                        (String) m.get("code"),
                        LocalTime.parse((String) m.get("start")),
                        LocalTime.parse((String) m.get("end")),
                        ((Number) m.get("breakMinutes")).intValue()))
                .toList();
    }

    static ReportViews.ShiftHoursReport assemble(
            ReportPeriod period, List<ReportQueries.ShiftRow> rows, List<ShiftHours.ShiftType> types) {
        var byDriver = new LinkedHashMap<UUID, List<ReportQueries.ShiftRow>>();
        for (var row : rows) {
            byDriver.computeIfAbsent(row.driverUserId(), k -> new ArrayList<>()).add(row);
        }
        var drivers = new ArrayList<ReportViews.DriverShiftHours>();
        for (var entry : byDriver.entrySet()) {
            var lines = new ArrayList<ReportViews.ShiftLine>();
            long worked = 0;
            long overtime = 0;
            long open = 0;
            for (var r : entry.getValue()) {
                var h = ShiftHours.of(r.startedAt(), r.endedAt(), types);
                if (h.workedMinutes() == null) {
                    open++;
                } else {
                    worked += h.workedMinutes();
                    overtime += h.overtimeMinutes() == null ? 0 : h.overtimeMinutes();
                }
                lines.add(new ReportViews.ShiftLine(
                        r.shiftId(),
                        r.businessDate(),
                        h.type().code(),
                        r.startedAt(),
                        r.endedAt(),
                        r.endReason(),
                        h.workedMinutes(),
                        h.overtimeMinutes()));
            }
            var first = entry.getValue().getFirst();
            drivers.add(new ReportViews.DriverShiftHours(
                    entry.getKey(), first.driverName(), lines.size(), open, worked, overtime, List.copyOf(lines)));
        }
        return new ReportViews.ShiftHoursReport(period.from(), period.to(), List.copyOf(drivers));
    }
}
