package vn.anlogistics.tms.reporting.web;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.reporting.application.ExportReportUseCase;
import vn.anlogistics.tms.reporting.application.KpiReportUseCase;
import vn.anlogistics.tms.reporting.application.OperationsReportUseCase;
import vn.anlogistics.tms.reporting.application.ReportViews;
import vn.anlogistics.tms.reporting.application.ShiftHoursReportUseCase;
import vn.anlogistics.tms.reporting.domain.GroupBy;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Báo cáo vận hành và bảng chỉ số (RPT-03; tab 4 § Báo cáo). Thiếu ngày thì lấy từ đầu tháng tới hôm nay. */
@RestController
@RequestMapping("/api/v1/reports")
class ReportController {

    private final ShiftHoursReportUseCase shiftHours;
    private final OperationsReportUseCase operations;
    private final KpiReportUseCase kpis;
    private final ExportReportUseCase export;

    ReportController(
            OperationsReportUseCase operations,
            KpiReportUseCase kpis,
            ExportReportUseCase export,
            ShiftHoursReportUseCase shiftHours) {
        this.shiftHours = shiftHours;
        this.operations = operations;
        this.kpis = kpis;
        this.export = export;
    }

    @GetMapping("/operations")
    @UseCaseEndpoint(OperationsReportUseCase.class)
    ReportViews.OperationsReport operations(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Nullable LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Nullable LocalDate to,
            @RequestParam(defaultValue = "DAY") GroupBy groupBy) {
        return operations.handle(from, to, groupBy);
    }

    @GetMapping("/operations/export")
    @UseCaseEndpoint(ExportReportUseCase.class)
    ExportReportUseCase.ReportExportJob exportReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Nullable LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Nullable LocalDate to,
            @RequestParam(defaultValue = "DAY") GroupBy groupBy) {
        return export.handle(from, to, groupBy);
    }

    @GetMapping("/kpis")
    @UseCaseEndpoint(KpiReportUseCase.class)
    ReportViews.KpiReport kpis(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Nullable LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Nullable LocalDate to) {
        return kpis.handle(from, to);
    }

    @GetMapping("/shift-hours")
    @UseCaseEndpoint(ShiftHoursReportUseCase.class)
    ReportViews.ShiftHoursReport shiftHours(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Nullable LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Nullable LocalDate to) {
        return shiftHours.handle(from, to);
    }
}
