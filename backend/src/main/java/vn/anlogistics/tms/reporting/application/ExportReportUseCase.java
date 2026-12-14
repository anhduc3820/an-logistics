package vn.anlogistics.tms.reporting.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.reporting.domain.GroupBy;
import vn.anlogistics.tms.reporting.domain.ReportPeriod;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ExportJobs;
import vn.anlogistics.tms.shared.ExportKind;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * RPT-03: {@code GET /reports/operations/export} (Đ-44). Ghi việc vào {@code shared.export_jobs}, dựng file lên S3
 * {@code exports/reports/<companyId>/<jobId>.xlsx}; người dùng lấy URL ký sẵn qua {@code GET /exports/{id}}.
 */
@Component
public class ExportReportUseCase {

    public record ReportExportJob(UUID jobId, String status) {}

    private static final Logger log = LoggerFactory.getLogger(ExportReportUseCase.class);
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final CompanyContext context;
    private final ReportReader reader;
    private final ExportJobs jobs;
    private final FileStorage storage;
    private final IdGenerator ids;
    private final Clock clock;
    private final SettingsApi settings;
    private final JsonMapper json;
    private final TransactionTemplate write;
    private final TransactionTemplate read;

    ExportReportUseCase(
            CompanyContext context,
            ReportReader reader,
            ExportJobs jobs,
            FileStorage storage,
            IdGenerator ids,
            Clock clock,
            JsonMapper json,
            PlatformTransactionManager transactions,
            SettingsApi settings) {
        this.settings = settings;
        this.context = context;
        this.reader = reader;
        this.jobs = jobs;
        this.storage = storage;
        this.ids = ids;
        this.clock = clock;
        this.json = json;
        this.write = new TransactionTemplate(transactions);
        this.read = new TransactionTemplate(transactions);
        this.read.setReadOnly(true);
    }

    @RequiresPermission(Permission.REPORT_EXPORT)
    public ReportExportJob handle(@Nullable LocalDate from, @Nullable LocalDate to, GroupBy groupBy) {
        var companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var cutoff = LocalTime.parse(settings.get(companyId, SettingKey.BUSINESS_DAY_CUTOFF_TIME));
        var period = ReportPeriod.of(from, to, BusinessTime.businessDate(clock.instant(), cutoff));

        UUID jobId = ids.newId();
        var params = new HashMap<String, Object>();
        params.put("from", period.from().toString());
        params.put("to", period.to().toString());
        params.put("groupBy", groupBy.name());
        String paramsJson = json.writeValueAsString(params);
        // mỗi bước một giao dịch: lỗi khi dựng file không được làm mất dòng việc xuất
        write.executeWithoutResult(
                tx -> jobs.create(jobId, companyId, actorId, ExportKind.REPORT_XLSX, paramsJson, Instant.now(clock)));
        try {
            byte[] file = read.execute(tx -> ReportExcelWriter.write(
                    reader.operations(companyId, period, groupBy), reader.kpis(companyId, period)));
            String key = "exports/reports/" + companyId + "/" + jobId + ".xlsx";
            storage.putObject(FileStorage.Bucket.EXPORTS, key, file, XLSX);
            write.executeWithoutResult(tx -> jobs.markDone(companyId, jobId, key, Instant.now(clock)));
            return new ReportExportJob(jobId, ExportJobs.Status.DONE.name());
        } catch (RuntimeException e) {
            log.error("Report export job {} failed", jobId, e);
            write.executeWithoutResult(tx -> jobs.markFailed(companyId, jobId, "EXPORT_FAILED", Instant.now(clock)));
            return new ReportExportJob(jobId, ExportJobs.Status.FAILED.name());
        }
    }
}
