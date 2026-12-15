package vn.anlogistics.tms.settlement.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;
import vn.anlogistics.tms.settlement.domain.PhotoLinkCode;
import vn.anlogistics.tms.settlement.domain.StatementLineData;
import vn.anlogistics.tms.settlement.domain.StatementTemplate;
import vn.anlogistics.tms.settlement.domain.StatementVersionLine;
import vn.anlogistics.tms.settlement.infrastructure.PhotoLinkStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementVersionStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.ExportJobs;
import vn.anlogistics.tms.shared.ExportKind;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * RPT-01: {@code GET /settlement/periods/{id}/export}. Ghi việc vào {@code shared.export_jobs}, dựng file lên S3
 * {@code exports/statements/<companyId>/<jobId>}; người dùng lấy URL ký sẵn qua {@code GET /exports/{id}}. Kỳ đã chốt
 * thì xuất từ phiên bản bất biến (BR-24), kỳ đang mở thì xuất dòng đang làm việc và ghi rõ là bản nháp.
 */
@Component
public class ExportStatementUseCase {

    public enum Format {
        XLSX,
        PDF
    }

    public record StatementExportJob(UUID jobId, String status) {}

    private static final Logger log = LoggerFactory.getLogger(ExportStatementUseCase.class);

    private final CompanyContext context;
    private final StatementStore store;
    private final StatementVersionStore versions;
    private final PhotoLinkStore photoLinks;
    private final MasterdataApi masterdata;
    private final SettingsApi settings;
    private final ExportJobs jobs;
    private final FileStorage storage;
    private final StatementPdfWriter pdf;
    private final IdGenerator ids;
    private final Clock clock;
    private final JsonMapper json;
    private final TransactionTemplate write;
    private final TransactionTemplate read;
    private final String publicUrl;
    private final SecureRandom random = new SecureRandom();

    ExportStatementUseCase(
            CompanyContext context,
            StatementStore store,
            StatementVersionStore versions,
            PhotoLinkStore photoLinks,
            MasterdataApi masterdata,
            SettingsApi settings,
            ExportJobs jobs,
            FileStorage storage,
            StatementPdfWriter pdf,
            IdGenerator ids,
            Clock clock,
            JsonMapper json,
            PlatformTransactionManager transactions,
            @Value("${tms.public-url}") String publicUrl) {
        this.context = context;
        this.store = store;
        this.versions = versions;
        this.photoLinks = photoLinks;
        this.masterdata = masterdata;
        this.settings = settings;
        this.jobs = jobs;
        this.storage = storage;
        this.pdf = pdf;
        this.ids = ids;
        this.clock = clock;
        this.json = json;
        this.write = new TransactionTemplate(transactions);
        this.read = new TransactionTemplate(transactions);
        this.read.setReadOnly(true);
        this.publicUrl = publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl;
    }

    private record Source(
            StatementTemplate template,
            String customerName,
            StatementStore.PeriodRow period,
            int versionNo,
            String versionLabel,
            List<StatementVersionLine> lines) {}

    private record Link(String code, UUID proofId, String s3Key) {}

    @RequiresPermission(Permission.STATEMENT_EXPORT)
    public StatementExportJob handle(UUID periodId, @Nullable String templateCode, Format format) {
        var companyId = context.requireCompanyId();
        UUID actorId = context.currentActor().map(Actor::userId).orElseThrow();
        if (templateCode != null && !StatementTemplate.isKnown(templateCode)) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("template", "UNSUPPORTED_TEMPLATE", "Mẫu bảng kê không hỗ trợ")));
        }
        Source source = read.execute(tx -> load(companyId, periodId, templateCode));

        UUID jobId = ids.newId();
        var params = new HashMap<String, Object>();
        params.put("periodId", periodId);
        params.put("template", source.template().code());
        params.put("format", format.name());
        params.put("versionNo", source.versionNo());
        var kind = format == Format.PDF ? ExportKind.STATEMENT_PDF : ExportKind.STATEMENT_XLSX;
        String paramsJson = json.writeValueAsString(params);
        // Mỗi bước một giao dịch: lỗi khi dựng file không được làm mất dòng việc xuất
        write.executeWithoutResult(tx -> jobs.create(jobId, companyId, actorId, kind, paramsJson, Instant.now(clock)));

        try {
            var links = new HashMap<UUID, Link>();
            var document = new StatementDocument(
                    source.template(),
                    source.customerName(),
                    source.period().periodStart(),
                    source.period().periodEnd(),
                    source.versionLabel(),
                    source.template().headers(source.lines()),
                    source.template().rows(source.lines()),
                    proof -> publicUrl + "/p/" + linkFor(links, proof).code());
            byte[] file = format == Format.PDF ? pdf.write(document) : StatementExcelWriter.write(document);
            // Đường dẫn phải lưu xong trước khi file có thể tải về
            saveLinks(companyId, List.copyOf(links.values()));
            String key = "exports/statements/" + companyId + "/" + jobId + "."
                    + format.name().toLowerCase(java.util.Locale.ROOT);
            storage.putObject(FileStorage.Bucket.EXPORTS, key, file, contentType(format));
            write.executeWithoutResult(tx -> jobs.markDone(companyId, jobId, key, Instant.now(clock)));
            return new StatementExportJob(jobId, ExportJobs.Status.DONE.name());
        } catch (RuntimeException e) {
            log.error("Statement export job {} failed", jobId, e);
            write.executeWithoutResult(tx -> jobs.markFailed(companyId, jobId, "EXPORT_FAILED", Instant.now(clock)));
            return new StatementExportJob(jobId, ExportJobs.Status.FAILED.name());
        }
    }

    private Link linkFor(HashMap<UUID, Link> links, StatementLineData.ProofRef proof) {
        return links.computeIfAbsent(
                proof.proofId(), id -> new Link(PhotoLinkCode.generate(random), id, proof.s3Key()));
    }

    private void saveLinks(UUID companyId, List<Link> links) {
        if (links.isEmpty()) {
            return;
        }
        var now = Instant.now(clock);
        var expiresAt = now.plus(Duration.ofDays(settings.get(companyId, SettingKey.STATEMENT_PHOTO_LINK_DAYS)));
        write.executeWithoutResult(tx ->
                links.forEach(l -> photoLinks.insert(l.code(), companyId, l.proofId(), l.s3Key(), expiresAt, now)));
    }

    private Source load(UUID companyId, UUID periodId, @Nullable String templateCode) {
        var period = store.findPeriodById(companyId, periodId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var view = SettlementViews.toPeriodView(period, masterdata);
        String code = templateCode != null ? templateCode : view.statementTemplate();
        var template = StatementTemplate.of(StatementTemplate.isKnown(code) ? code : "STANDARD");

        List<StatementVersionLine> lines;
        String label;
        int versionNo = 0;
        if (period.status().isClosed()) {
            var version = versions.findVersionByNo(companyId, periodId, period.currentVersion())
                    .orElseThrow(() -> new IllegalStateException("Closed period without version " + periodId));
            versionNo = version.versionNo();
            lines = version.lines();
            label = "Phiên bản " + versionNo + ", chốt lúc " + StatementDocument.DATE_TIME.format(version.closedAt());
        } else {
            lines = store.listLinesByPeriod(companyId, periodId).stream()
                    .map(l -> new StatementVersionLine(l.orderId(), l.tripId(), l.flags(), l.data()))
                    .toList();
            label = "BẢN NHÁP — kỳ chưa chốt, số liệu có thể thay đổi";
        }
        var sorted = new ArrayList<>(lines);
        sorted.sort(Comparator.comparing(
                        (StatementVersionLine l) -> l.data().completedAt(),
                        Comparator.nullsLast(Comparator.<Instant>naturalOrder()))
                .thenComparing(l -> l.data().orderCode()));
        String customerName = view.customerName() == null ? "" : view.customerName();
        return new Source(template, customerName, period, versionNo, label, sorted);
    }

    private static String contentType(Format format) {
        return format == Format.PDF
                ? "application/pdf"
                : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    }
}
