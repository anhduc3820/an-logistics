package vn.anlogistics.tms.settlement.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.settlement.domain.DiscrepancyStatus;
import vn.anlogistics.tms.settlement.domain.ReopenRequestStatus;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodStatus;
import vn.anlogistics.tms.settlement.domain.StatementLineData;
import vn.anlogistics.tms.settlement.domain.VersionDiff;
import vn.anlogistics.tms.settlement.infrastructure.PeriodDiscrepancyStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementStore;
import vn.anlogistics.tms.settlement.infrastructure.StatementVersionStore;

/** DTO hiển thị kỳ đối soát và dòng bảng kê (RPT-01, RPT-02). */
public final class SettlementViews {

    public record PeriodView(
            UUID id,
            UUID customerId,
            @Nullable String customerName,
            @Nullable UUID contractId,
            @Nullable String contractCode,
            String statementTemplate,
            LocalDate periodStart,
            LocalDate periodEnd,
            SettlementPeriodStatus status,
            int currentVersion,
            @Nullable LocalDate customerConfirmedOn,
            @Nullable String customerConfirmedBy,
            @Nullable String customerConfirmationNote,
            int lineCount,
            long version) {}

    public record LineView(
            UUID id,
            @Nullable UUID periodId,
            UUID customerId,
            @Nullable String customerName,
            @Nullable UUID contractId,
            @Nullable String contractCode,
            UUID orderId,
            @Nullable UUID tripId,
            List<String> flags,
            StatementLineData data,
            Instant updatedAt,
            long version) {}

    public record PeriodLinesView(PeriodView period, List<LineView> lines) {}

    public record VersionSummaryView(
            UUID id, UUID periodId, int versionNo, Instant closedAt, UUID closedBy, int lineCount, String checksum) {

        static VersionSummaryView of(StatementVersionStore.VersionSummaryRow row) {
            return new VersionSummaryView(
                    row.id(),
                    row.periodId(),
                    row.versionNo(),
                    row.closedAt(),
                    row.closedBy(),
                    row.lineCount(),
                    row.checksum());
        }
    }

    public record ReopenRequestView(
            UUID id,
            UUID periodId,
            String reasonCode,
            @Nullable String reasonText,
            ReopenRequestStatus status,
            UUID createdBy,
            Instant createdAt,
            @Nullable UUID decidedBy,
            @Nullable Instant decidedAt,
            @Nullable String decisionNote,
            long version) {

        static ReopenRequestView of(StatementVersionStore.ReopenRequestRow row) {
            return new ReopenRequestView(
                    row.id(),
                    row.periodId(),
                    row.reasonCode(),
                    row.reasonText(),
                    row.status(),
                    row.createdBy(),
                    row.createdAt(),
                    row.decidedBy(),
                    row.decidedAt(),
                    row.decisionNote(),
                    row.version());
        }
    }

    /** Thay đổi đến sau khi kỳ đã chốt (BR-24, Đ-68). */
    public record DiscrepancyView(
            UUID id,
            UUID periodId,
            @Nullable String customerName,
            LocalDate periodStart,
            LocalDate periodEnd,
            int periodVersion,
            UUID orderId,
            String orderCode,
            List<VersionDiff.FieldChange> changes,
            Instant detectedAt,
            DiscrepancyStatus status,
            @Nullable UUID resolvedBy,
            @Nullable Instant resolvedAt,
            @Nullable String note,
            long version) {}

    private SettlementViews() {}

    static DiscrepancyView toDiscrepancyView(
            UUID companyId, PeriodDiscrepancyStore.DiscrepancyRow row, MasterdataApi masterdata) {
        return new DiscrepancyView(
                row.id(),
                row.periodId(),
                masterdata.findCustomerName(companyId, row.customerId()).orElse(null),
                row.periodStart(),
                row.periodEnd(),
                row.periodVersion(),
                row.orderId(),
                row.orderCode(),
                row.changes(),
                row.detectedAt(),
                row.status(),
                row.resolvedBy(),
                row.resolvedAt(),
                row.note(),
                row.version());
    }

    static PeriodView toPeriodView(StatementStore.PeriodRow row, MasterdataApi masterdata) {
        String customerName =
                masterdata.findCustomerName(row.companyId(), row.customerId()).orElse(null);
        String contractCode = null;
        String template = "STANDARD";
        if (row.contractId() != null) {
            contractCode = masterdata
                    .findContractCode(row.companyId(), row.contractId())
                    .orElse(null);
            template = masterdata
                    .findPeriodRule(row.companyId(), row.contractId())
                    .map(MasterdataApi.ContractPeriodRule::statementTemplate)
                    .orElse("STANDARD");
        }
        return new PeriodView(
                row.id(),
                row.customerId(),
                customerName,
                row.contractId(),
                contractCode,
                template,
                row.periodStart(),
                row.periodEnd(),
                row.status(),
                row.currentVersion(),
                row.customerConfirmedOn(),
                row.customerConfirmedBy(),
                row.customerConfirmationNote(),
                row.lineCount(),
                row.version());
    }

    static LineView toLineView(StatementStore.LineRow row, MasterdataApi masterdata) {
        String customerName =
                masterdata.findCustomerName(row.companyId(), row.customerId()).orElse(null);
        String contractCode = row.contractId() == null
                ? null
                : masterdata.findContractCode(row.companyId(), row.contractId()).orElse(null);
        return new LineView(
                row.id(),
                row.periodId(),
                row.customerId(),
                customerName,
                row.contractId(),
                contractCode,
                row.orderId(),
                row.tripId(),
                row.flags(),
                row.data(),
                row.updatedAt(),
                row.version());
    }
}
