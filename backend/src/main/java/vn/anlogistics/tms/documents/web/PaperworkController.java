package vn.anlogistics.tms.documents.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.documents.application.ListPaperworkUseCase;
import vn.anlogistics.tms.documents.application.PaperworkViews;
import vn.anlogistics.tms.documents.application.ReceivePaperworkUseCase;
import vn.anlogistics.tms.documents.application.ReturnPaperworkUseCase;
import vn.anlogistics.tms.documents.domain.PaperworkStatus;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Chứng từ gốc (DOC-01; tab 4 § Chứng từ). */
@RestController
@RequestMapping("/api/v1/paperwork")
class PaperworkController {

    record PaperworkActionRequest(
            @NotNull Long version,
            @Nullable @Size(max = 500) String note) {}

    private final ListPaperworkUseCase list;
    private final ReceivePaperworkUseCase receive;
    private final ReturnPaperworkUseCase returnToCustomer;

    PaperworkController(
            ListPaperworkUseCase list, ReceivePaperworkUseCase receive, ReturnPaperworkUseCase returnToCustomer) {
        this.list = list;
        this.receive = receive;
        this.returnToCustomer = returnToCustomer;
    }

    @GetMapping
    @UseCaseEndpoint(ListPaperworkUseCase.class)
    PageResult<PaperworkViews.PaperworkView> list(
            @RequestParam(required = false) @Nullable PaperworkStatus status,
            @RequestParam(required = false) @Nullable UUID driverId,
            @RequestParam(required = false) @Nullable UUID customerId,
            @RequestParam(required = false) @Size(max = 40) @Nullable String orderCode,
            @RequestParam(required = false) @Nullable Instant from,
            @RequestParam(required = false) @Nullable Instant to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return list.handle(
                new ListPaperworkUseCase.Query(status, driverId, customerId, orderCode, from, to), page, size);
    }

    @PostMapping("/{orderId}/receive")
    @UseCaseEndpoint(ReceivePaperworkUseCase.class)
    PaperworkViews.PaperworkView receive(@PathVariable UUID orderId, @Valid @RequestBody PaperworkActionRequest body) {
        return receive.handle(new ReceivePaperworkUseCase.Command(orderId, body.note(), body.version()));
    }

    @PostMapping("/{orderId}/return-to-customer")
    @UseCaseEndpoint(ReturnPaperworkUseCase.class)
    PaperworkViews.PaperworkView returnToCustomer(
            @PathVariable UUID orderId, @Valid @RequestBody PaperworkActionRequest body) {
        return returnToCustomer.handle(new ReturnPaperworkUseCase.Command(orderId, body.note(), body.version()));
    }
}
