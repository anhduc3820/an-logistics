package vn.anlogistics.tms.settlement.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.settlement.application.GetAwaitingPaperworkLinesUseCase;
import vn.anlogistics.tms.settlement.application.GetPeriodLinesUseCase;
import vn.anlogistics.tms.settlement.application.GetPeriodsUseCase;
import vn.anlogistics.tms.settlement.application.SettlementViews;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodStatus;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Đối soát và chốt kỳ (RPT-01, RPT-02; tab 4 § Đối soát). */
@RestController
@RequestMapping("/api/v1/settlement")
class SettlementController {

    private final GetPeriodsUseCase getPeriods;
    private final GetPeriodLinesUseCase getPeriodLines;
    private final GetAwaitingPaperworkLinesUseCase getAwaitingPaperwork;

    SettlementController(
            GetPeriodsUseCase getPeriods,
            GetPeriodLinesUseCase getPeriodLines,
            GetAwaitingPaperworkLinesUseCase getAwaitingPaperwork) {
        this.getPeriods = getPeriods;
        this.getPeriodLines = getPeriodLines;
        this.getAwaitingPaperwork = getAwaitingPaperwork;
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

    @GetMapping("/awaiting-paperwork")
    @UseCaseEndpoint(GetAwaitingPaperworkLinesUseCase.class)
    List<SettlementViews.LineView> listAwaitingPaperwork(@RequestParam(required = false) @Nullable UUID customerId) {
        return getAwaitingPaperwork.handle(customerId);
    }
}
