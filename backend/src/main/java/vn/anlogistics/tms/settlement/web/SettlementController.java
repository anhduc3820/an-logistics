package vn.anlogistics.tms.settlement.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.settlement.application.ApproveReopenUseCase;
import vn.anlogistics.tms.settlement.application.ClosePeriodUseCase;
import vn.anlogistics.tms.settlement.application.DiffVersionsUseCase;
import vn.anlogistics.tms.settlement.application.ExportStatementUseCase;
import vn.anlogistics.tms.settlement.application.GetAwaitingPaperworkLinesUseCase;
import vn.anlogistics.tms.settlement.application.GetPeriodLinesUseCase;
import vn.anlogistics.tms.settlement.application.GetPeriodReadinessUseCase;
import vn.anlogistics.tms.settlement.application.GetPeriodsUseCase;
import vn.anlogistics.tms.settlement.application.GetVersionsUseCase;
import vn.anlogistics.tms.settlement.application.IgnoreDiscrepancyUseCase;
import vn.anlogistics.tms.settlement.application.ListDiscrepanciesUseCase;
import vn.anlogistics.tms.settlement.application.ListReopenRequestsUseCase;
import vn.anlogistics.tms.settlement.application.RecordCustomerConfirmationUseCase;
import vn.anlogistics.tms.settlement.application.RejectReopenUseCase;
import vn.anlogistics.tms.settlement.application.RequestReopenUseCase;
import vn.anlogistics.tms.settlement.application.SettlementViews;
import vn.anlogistics.tms.settlement.domain.DiscrepancyStatus;
import vn.anlogistics.tms.settlement.domain.PeriodReadiness;
import vn.anlogistics.tms.settlement.domain.ReopenRequestStatus;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodStatus;
import vn.anlogistics.tms.settlement.domain.VersionDiff;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Đối soát và chốt kỳ (RPT-01, RPT-02; tab 4 § Đối soát). */
@RestController
@RequestMapping("/api/v1/settlement")
class SettlementController {

    record CustomerConfirmationBody(
            @NotNull Long version,
            @NotNull LocalDate confirmedOn,
            @Nullable @Size(max = 200) String confirmedBy,
            @Nullable @Size(max = 500) String note) {}

    record ClosePeriodBody(
            @NotNull Long version,
            @Nullable @Size(max = 20) List<@NotNull @Size(max = 64) String> acknowledgedWarnings) {}

    record RequestReopenBody(
            @NotNull Long version,
            @Nullable @Size(max = 64) String reasonCode,
            @Nullable @Size(max = 500) String reasonText) {}

    record DecideReopenBody(
            @NotNull Long version,
            @Nullable @Size(max = 500) String decisionNote) {}

    record IgnoreDiscrepancyBody(
            @NotNull Long version,
            @Nullable @Size(max = 500) String note) {}

    private final GetPeriodsUseCase getPeriods;
    private final GetPeriodLinesUseCase getPeriodLines;
    private final GetAwaitingPaperworkLinesUseCase getAwaitingPaperwork;
    private final GetPeriodReadinessUseCase getReadiness;
    private final ClosePeriodUseCase closePeriod;
    private final RequestReopenUseCase requestReopen;
    private final ApproveReopenUseCase approveReopen;
    private final RejectReopenUseCase rejectReopen;
    private final ListReopenRequestsUseCase listReopenRequests;
    private final GetVersionsUseCase getVersions;
    private final DiffVersionsUseCase diffVersions;
    private final ExportStatementUseCase exportStatement;
    private final RecordCustomerConfirmationUseCase recordConfirmation;
    private final ListDiscrepanciesUseCase listDiscrepancies;
    private final IgnoreDiscrepancyUseCase ignoreDiscrepancy;

    SettlementController(
            GetPeriodsUseCase getPeriods,
            GetPeriodLinesUseCase getPeriodLines,
            GetAwaitingPaperworkLinesUseCase getAwaitingPaperwork,
            GetPeriodReadinessUseCase getReadiness,
            ClosePeriodUseCase closePeriod,
            RequestReopenUseCase requestReopen,
            ApproveReopenUseCase approveReopen,
            RejectReopenUseCase rejectReopen,
            ListReopenRequestsUseCase listReopenRequests,
            GetVersionsUseCase getVersions,
            DiffVersionsUseCase diffVersions,
            ExportStatementUseCase exportStatement,
            RecordCustomerConfirmationUseCase recordConfirmation,
            ListDiscrepanciesUseCase listDiscrepancies,
            IgnoreDiscrepancyUseCase ignoreDiscrepancy) {
        this.getPeriods = getPeriods;
        this.getPeriodLines = getPeriodLines;
        this.getAwaitingPaperwork = getAwaitingPaperwork;
        this.getReadiness = getReadiness;
        this.closePeriod = closePeriod;
        this.requestReopen = requestReopen;
        this.approveReopen = approveReopen;
        this.rejectReopen = rejectReopen;
        this.listReopenRequests = listReopenRequests;
        this.getVersions = getVersions;
        this.diffVersions = diffVersions;
        this.exportStatement = exportStatement;
        this.recordConfirmation = recordConfirmation;
        this.listDiscrepancies = listDiscrepancies;
        this.ignoreDiscrepancy = ignoreDiscrepancy;
    }

    @GetMapping("/periods")
    @UseCaseEndpoint(GetPeriodsUseCase.class)
    PageResult<SettlementViews.PeriodView> listPeriods(
            @RequestParam(required = false) @Nullable UUID customerId,
            @RequestParam(required = false) @Nullable SettlementPeriodStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return getPeriods.handle(customerId, status, page, size);
    }

    @GetMapping("/periods/{id}/lines")
    @UseCaseEndpoint(GetPeriodLinesUseCase.class)
    SettlementViews.PeriodLinesView getPeriodLines(@PathVariable UUID id) {
        return getPeriodLines.handle(id);
    }

    @GetMapping("/periods/{id}/export")
    @UseCaseEndpoint(ExportStatementUseCase.class)
    ExportStatementUseCase.StatementExportJob exportPeriod(
            @PathVariable UUID id,
            @RequestParam(required = false) @Nullable String template,
            @RequestParam(defaultValue = "xlsx") @Pattern(regexp = "xlsx|pdf") String format) {
        return exportStatement.handle(
                id, template, ExportStatementUseCase.Format.valueOf(format.toUpperCase(Locale.ROOT)));
    }

    @PostMapping("/periods/{id}/customer-confirmation")
    @UseCaseEndpoint(RecordCustomerConfirmationUseCase.class)
    SettlementViews.PeriodView confirmByCustomer(
            @PathVariable UUID id, @Valid @RequestBody CustomerConfirmationBody body) {
        return recordConfirmation.handle(new RecordCustomerConfirmationUseCase.Command(
                id, body.version(), body.confirmedOn(), body.confirmedBy(), body.note()));
    }

    @GetMapping("/awaiting-paperwork")
    @UseCaseEndpoint(GetAwaitingPaperworkLinesUseCase.class)
    List<SettlementViews.LineView> listAwaitingPaperwork(@RequestParam(required = false) @Nullable UUID customerId) {
        return getAwaitingPaperwork.handle(customerId);
    }

    @GetMapping("/periods/{id}/readiness")
    @UseCaseEndpoint(GetPeriodReadinessUseCase.class)
    PeriodReadiness readiness(@PathVariable UUID id) {
        return getReadiness.handle(id);
    }

    @PostMapping("/periods/{id}/close")
    @UseCaseEndpoint(ClosePeriodUseCase.class)
    ClosePeriodUseCase.CloseResult closePeriod(@PathVariable UUID id, @Valid @RequestBody ClosePeriodBody body) {
        var acknowledged = body.acknowledgedWarnings();
        return closePeriod.handle(
                new ClosePeriodUseCase.Command(id, body.version(), acknowledged == null ? List.of() : acknowledged));
    }

    @PostMapping("/periods/{id}/reopen-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(RequestReopenUseCase.class)
    SettlementViews.ReopenRequestView requestReopen(@PathVariable UUID id, @Valid @RequestBody RequestReopenBody body) {
        return requestReopen.handle(
                new RequestReopenUseCase.Command(id, body.version(), body.reasonCode(), body.reasonText()));
    }

    @GetMapping("/reopen-requests")
    @UseCaseEndpoint(ListReopenRequestsUseCase.class)
    PageResult<SettlementViews.ReopenRequestView> listReopenRequests(
            @RequestParam(required = false) @Nullable ReopenRequestStatus status,
            @RequestParam(required = false) @Nullable UUID periodId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return listReopenRequests.handle(status, periodId, page, size);
    }

    @PostMapping("/reopen-requests/{id}/approve")
    @UseCaseEndpoint(ApproveReopenUseCase.class)
    SettlementViews.ReopenRequestView approveReopen(@PathVariable UUID id, @Valid @RequestBody DecideReopenBody body) {
        return approveReopen.handle(new ApproveReopenUseCase.Command(id, body.version(), body.decisionNote()));
    }

    @PostMapping("/reopen-requests/{id}/reject")
    @UseCaseEndpoint(RejectReopenUseCase.class)
    SettlementViews.ReopenRequestView rejectReopen(@PathVariable UUID id, @Valid @RequestBody DecideReopenBody body) {
        return rejectReopen.handle(new RejectReopenUseCase.Command(id, body.version(), body.decisionNote()));
    }

    @GetMapping("/discrepancies")
    @UseCaseEndpoint(ListDiscrepanciesUseCase.class)
    PageResult<SettlementViews.DiscrepancyView> listDiscrepancies(
            @RequestParam(required = false) @Nullable DiscrepancyStatus status,
            @RequestParam(required = false) @Nullable UUID periodId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return listDiscrepancies.handle(status, periodId, page, size);
    }

    @PostMapping("/discrepancies/{id}/ignore")
    @UseCaseEndpoint(IgnoreDiscrepancyUseCase.class)
    SettlementViews.DiscrepancyView ignoreDiscrepancy(
            @PathVariable UUID id, @Valid @RequestBody IgnoreDiscrepancyBody body) {
        return ignoreDiscrepancy.handle(new IgnoreDiscrepancyUseCase.Command(id, body.version(), body.note()));
    }

    @GetMapping("/periods/{id}/versions")
    @UseCaseEndpoint(GetVersionsUseCase.class)
    List<SettlementViews.VersionSummaryView> getVersions(@PathVariable UUID id) {
        return getVersions.handle(id);
    }

    @GetMapping("/periods/{id}/versions/{a}/diff/{b}")
    @UseCaseEndpoint(DiffVersionsUseCase.class)
    VersionDiff.StatementVersionDiff diffVersions(
            @PathVariable UUID id, @PathVariable String a, @PathVariable String b) {
        return diffVersions.handle(id, a, b);
    }
}
