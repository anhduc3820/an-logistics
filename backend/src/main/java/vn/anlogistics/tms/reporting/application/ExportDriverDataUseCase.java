package vn.anlogistics.tms.reporting.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.reporting.infrastructure.DriverDataQueries;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditActions;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.ExportJobs;
import vn.anlogistics.tms.shared.ExportKind;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * {@code POST /drivers/{id}/data-export}: Quản trị xuất dữ liệu của một tài xế khi người đó yêu cầu (tab 7 § Dữ liệu cá
 * nhân). Ghi việc {@code DRIVER_DATA_ZIP} vào {@code shared.export_jobs}, file ZIP lên S3
 * {@code exports/drivers/<companyId>/<jobId>.zip}; lấy URL ký sẵn qua {@code GET /exports/{id}}. Mỗi lần xuất ghi
 * {@code PERSONAL_DATA_EXPORTED} vào nhật ký thao tác.
 */
@Component
public class ExportDriverDataUseCase {

    public record DriverDataExportJob(UUID jobId, String status) {}

    private static final Logger log = LoggerFactory.getLogger(ExportDriverDataUseCase.class);

    private final CompanyContext context;
    private final DriverDataQueries queries;
    private final ExportJobs jobs;
    private final FileStorage storage;
    private final IdGenerator ids;
    private final Clock clock;
    private final JsonMapper json;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate write;
    private final TransactionTemplate read;

    ExportDriverDataUseCase(
            CompanyContext context,
            DriverDataQueries queries,
            ExportJobs jobs,
            FileStorage storage,
            IdGenerator ids,
            Clock clock,
            JsonMapper json,
            ApplicationEventPublisher events,
            PlatformTransactionManager transactions) {
        this.context = context;
        this.queries = queries;
        this.jobs = jobs;
        this.storage = storage;
        this.ids = ids;
        this.clock = clock;
        this.json = json;
        this.events = events;
        this.write = new TransactionTemplate(transactions);
        this.read = new TransactionTemplate(transactions);
        this.read.setReadOnly(true);
    }

    @RequiresPermission(Permission.USER_MANAGE)
    public DriverDataExportJob handle(UUID driverId) {
        var companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        boolean found = Boolean.TRUE.equals(read.execute(tx -> queries.exists(companyId, driverId)));
        if (!found) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }

        UUID jobId = ids.newId();
        String paramsJson = json.writeValueAsString(Map.of("driverId", driverId.toString()));
        // việc xuất và nhật ký cùng một giao dịch: không có việc nào mà không có dấu vết truy cập (BR-30)
        write.executeWithoutResult(tx -> {
            jobs.create(jobId, companyId, actorId, ExportKind.DRIVER_DATA_ZIP, paramsJson, Instant.now(clock));
            events.publishEvent(new AuditRecord(
                    companyId,
                    AuditActions.PERSONAL_DATA_EXPORTED,
                    "Driver",
                    driverId,
                    null,
                    Map.of("exportJobId", jobId.toString(), "kind", ExportKind.DRIVER_DATA_ZIP.name()),
                    null,
                    null));
        });
        try {
            byte[] file = read.execute(tx -> queries.zip(companyId, driverId));
            String key = "exports/drivers/" + companyId + "/" + jobId + ".zip";
            storage.putObject(FileStorage.Bucket.EXPORTS, key, file, "application/zip");
            write.executeWithoutResult(tx -> jobs.markDone(companyId, jobId, key, Instant.now(clock)));
            return new DriverDataExportJob(jobId, ExportJobs.Status.DONE.name());
        } catch (RuntimeException e) {
            log.error("Driver data export job {} failed", jobId, e);
            write.executeWithoutResult(tx -> jobs.markFailed(companyId, jobId, "EXPORT_FAILED", Instant.now(clock)));
            return new DriverDataExportJob(jobId, ExportJobs.Status.FAILED.name());
        }
    }
}
