package vn.anlogistics.tms.dispatch.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import vn.anlogistics.tms.dispatch.application.ApproveCorrectionUseCase;
import vn.anlogistics.tms.dispatch.application.CorrectionViews;
import vn.anlogistics.tms.dispatch.application.ListCorrectionsUseCase;
import vn.anlogistics.tms.dispatch.application.RejectCorrectionUseCase;
import vn.anlogistics.tms.dispatch.application.RequestCorrectionUseCase;
import vn.anlogistics.tms.dispatch.domain.CorrectionField;
import vn.anlogistics.tms.dispatch.domain.CorrectionStatus;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Sửa số liệu sau khi chuyến hoàn thành và duyệt vượt ngưỡng (BR-22; tab 4 § Đơn hàng và điều phối). */
@RestController
@RequestMapping("/api/v1")
class CorrectionController {

    record RequestCorrectionBody(
            @Nullable UUID stopId,
            @NotNull CorrectionField field,
            @NotBlank @Size(max = 100) String newValue,
            @Nullable @Size(max = 64) String reasonCode,
            @Nullable @Size(max = 500) String reasonText) {}

    record DecideCorrectionBody(
            @NotNull Long version,
            @Nullable @Size(max = 500) String decisionNote) {}

    private final RequestCorrectionUseCase requestCorrection;
    private final ApproveCorrectionUseCase approveCorrection;
    private final RejectCorrectionUseCase rejectCorrection;
    private final ListCorrectionsUseCase listCorrections;

    CorrectionController(
            RequestCorrectionUseCase requestCorrection,
            ApproveCorrectionUseCase approveCorrection,
            RejectCorrectionUseCase rejectCorrection,
            ListCorrectionsUseCase listCorrections) {
        this.requestCorrection = requestCorrection;
        this.approveCorrection = approveCorrection;
        this.rejectCorrection = rejectCorrection;
        this.listCorrections = listCorrections;
    }

    @PostMapping("/trips/{id}/corrections")
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(RequestCorrectionUseCase.class)
    CorrectionViews.CorrectionView request(@PathVariable UUID id, @Valid @RequestBody RequestCorrectionBody body) {
        return requestCorrection.handle(new RequestCorrectionUseCase.Command(
                id, body.stopId(), body.field(), body.newValue(), body.reasonCode(), body.reasonText()));
    }

    @PostMapping("/corrections/{id}/approve")
    @UseCaseEndpoint(ApproveCorrectionUseCase.class)
    CorrectionViews.CorrectionView approve(@PathVariable UUID id, @Valid @RequestBody DecideCorrectionBody body) {
        return approveCorrection.handle(new ApproveCorrectionUseCase.Command(id, body.version(), body.decisionNote()));
    }

    @PostMapping("/corrections/{id}/reject")
    @UseCaseEndpoint(RejectCorrectionUseCase.class)
    CorrectionViews.CorrectionView reject(@PathVariable UUID id, @Valid @RequestBody DecideCorrectionBody body) {
        return rejectCorrection.handle(new RejectCorrectionUseCase.Command(id, body.version(), body.decisionNote()));
    }

    @GetMapping("/corrections")
    @UseCaseEndpoint(ListCorrectionsUseCase.class)
    PageResult<CorrectionViews.CorrectionView> list(
            @RequestParam(required = false) @Nullable CorrectionStatus status,
            @RequestParam(required = false) @Nullable UUID tripId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return listCorrections.handle(status, tripId, page, size);
    }
}
