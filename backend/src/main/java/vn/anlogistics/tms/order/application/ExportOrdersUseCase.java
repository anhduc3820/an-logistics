package vn.anlogistics.tms.order.application;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.infrastructure.OrderSearchStore;
import vn.anlogistics.tms.shared.AccessScope;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ExportJobs;
import vn.anlogistics.tms.shared.ExportKind;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * ORD-05: xuất Excel theo bộ lọc ({@code GET /orders/export}). Tạo việc trong {@code shared.export_jobs}, ghi
 * {@code SXSSFWorkbook} lên S3 {@code exports/orders/<companyId>/<jobId>.xlsx}; người dùng lấy URL ký sẵn qua
 * {@code GET /exports/{id}}.
 */
@Component
public class ExportOrdersUseCase {

    /** Số dòng tối đa mỗi lần xuất. */
    public static final int MAX_ROWS = 100_000;

    private static final Logger log = LoggerFactory.getLogger(ExportOrdersUseCase.class);

    public record Result(UUID jobId, String status) {}

    private final CompanyContext context;
    private final OrderSearchStore searchStore;
    private final ExportJobs jobs;
    private final FileStorage storage;
    private final IdGenerator ids;
    private final Clock clock;
    private final JsonMapper json;
    private final TransactionTemplate write;
    private final TransactionTemplate read;

    ExportOrdersUseCase(
            CompanyContext context,
            OrderSearchStore searchStore,
            ExportJobs jobs,
            FileStorage storage,
            IdGenerator ids,
            Clock clock,
            JsonMapper json,
            PlatformTransactionManager transactions) {
        this.context = context;
        this.searchStore = searchStore;
        this.jobs = jobs;
        this.storage = storage;
        this.ids = ids;
        this.clock = clock;
        this.json = json;
        this.write = new TransactionTemplate(transactions);
        this.read = new TransactionTemplate(transactions);
        this.read.setReadOnly(true);
    }

    @RequiresPermission(Permission.ORDER_READ)
    public Result handle(
            @Nullable String q,
            @Nullable OrderStatus status,
            @Nullable UUID customerId,
            @Nullable UUID branchId,
            @Nullable Instant fromDate,
            @Nullable Instant toDate) {
        var companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        UUID jobId = ids.newId();
        var params = new HashMap<String, Object>();
        params.put("q", q);
        params.put("status", status == null ? null : status.name());
        params.put("customerId", customerId);
        params.put("branchId", branchId);
        params.put("fromDate", fromDate == null ? null : fromDate.toString());
        params.put("toDate", toDate == null ? null : toDate.toString());
        String paramsJson = json.writeValueAsString(params);
        // Mỗi bước một giao dịch: lỗi khi đọc dữ liệu không được làm mất dòng việc xuất
        write.executeWithoutResult(
                tx -> jobs.create(jobId, companyId, actorId, ExportKind.ORDERS_XLSX, paramsJson, Instant.now(clock)));

        var criteria = new OrderSearchStore.SearchCriteria(q, status, customerId, branchId, fromDate, toDate);
        var scope = AccessScope.company(companyId);
        try {
            byte[] file = read.execute(tx -> OrdersExcelWriter.write(
                    sink -> searchStore.streamForExport(companyId, criteria, scope, MAX_ROWS, sink)));
            String key = "exports/orders/" + companyId + "/" + jobId + ".xlsx";
            storage.putObject(
                    FileStorage.Bucket.EXPORTS,
                    key,
                    file,
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            write.executeWithoutResult(tx -> jobs.markDone(companyId, jobId, key, Instant.now(clock)));
            return new Result(jobId, ExportJobs.Status.DONE.name());
        } catch (RuntimeException e) {
            log.error("Order export job {} failed", jobId, e);
            write.executeWithoutResult(tx -> jobs.markFailed(companyId, jobId, "EXPORT_FAILED", Instant.now(clock)));
            return new Result(jobId, ExportJobs.Status.FAILED.name());
        }
    }
}
