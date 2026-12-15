package vn.anlogistics.tms.order.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.order.application.ArchiveRecurringOrderUseCase;
import vn.anlogistics.tms.order.application.CreateRecurringOrderUseCase;
import vn.anlogistics.tms.order.application.GetRecurringOrderUseCase;
import vn.anlogistics.tms.order.application.ListRecurringOrdersUseCase;
import vn.anlogistics.tms.order.application.PauseRecurringOrderUseCase;
import vn.anlogistics.tms.order.application.PreviewRecurringOrderUseCase;
import vn.anlogistics.tms.order.application.RecurringViews;
import vn.anlogistics.tms.order.application.ResumeRecurringOrderUseCase;
import vn.anlogistics.tms.order.application.UpdateRecurringOrderUseCase;
import vn.anlogistics.tms.order.domain.RecurringTemplate;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** ORD-06: mẫu đơn định kỳ (tab 4 § Đơn hàng và điều phối, Đ-49). */
@RestController
@RequestMapping("/api/v1/recurring-orders")
class RecurringOrderController {

    record RecurringOrderRequest(
            @NotBlank @Size(max = 200) String name,
            @NotNull UUID customerId,
            @Nullable UUID contractId,
            @NotNull @Valid RecurringTemplate template,
            @NotEmpty List<@Min(1) @Max(7) Integer> weekdays,
            @NotNull LocalDate validFrom,
            @Nullable LocalDate validTo,
            @NotNull List<LocalDate> skipDates,
            @Nullable Long version) {

        RecurringViews.RecurringInput toInput() {
            return new RecurringViews.RecurringInput(
                    name, customerId, contractId, template, weekdays, validFrom, validTo, skipDates);
        }
    }

    record RecurringVersionRequest(long version) {}

    private final ListRecurringOrdersUseCase list;
    private final GetRecurringOrderUseCase get;
    private final CreateRecurringOrderUseCase create;
    private final UpdateRecurringOrderUseCase update;
    private final PauseRecurringOrderUseCase pause;
    private final ResumeRecurringOrderUseCase resume;
    private final ArchiveRecurringOrderUseCase archive;
    private final PreviewRecurringOrderUseCase preview;

    RecurringOrderController(
            ListRecurringOrdersUseCase list,
            GetRecurringOrderUseCase get,
            CreateRecurringOrderUseCase create,
            UpdateRecurringOrderUseCase update,
            PauseRecurringOrderUseCase pause,
            ResumeRecurringOrderUseCase resume,
            ArchiveRecurringOrderUseCase archive,
            PreviewRecurringOrderUseCase preview) {
        this.list = list;
        this.get = get;
        this.create = create;
        this.update = update;
        this.pause = pause;
        this.resume = resume;
        this.archive = archive;
        this.preview = preview;
    }

    @GetMapping
    @UseCaseEndpoint(ListRecurringOrdersUseCase.class)
    List<RecurringViews.RecurringOrderView> list(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return list.handle(includeArchived);
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetRecurringOrderUseCase.class)
    RecurringViews.RecurringOrderView get(@PathVariable UUID id) {
        return get.handle(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateRecurringOrderUseCase.class)
    RecurringViews.RecurringOrderView create(@Valid @RequestBody RecurringOrderRequest body) {
        return create.handle(body.toInput());
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateRecurringOrderUseCase.class)
    RecurringViews.RecurringOrderView update(@PathVariable UUID id, @Valid @RequestBody RecurringOrderRequest body) {
        return update.handle(id, body.version() == null ? -1L : body.version(), body.toInput());
    }

    @PostMapping("/{id}/pause")
    @UseCaseEndpoint(PauseRecurringOrderUseCase.class)
    RecurringViews.RecurringOrderView pause(@PathVariable UUID id, @Valid @RequestBody RecurringVersionRequest body) {
        return pause.handle(id, body.version());
    }

    @PostMapping("/{id}/resume")
    @UseCaseEndpoint(ResumeRecurringOrderUseCase.class)
    RecurringViews.RecurringOrderView resume(@PathVariable UUID id, @Valid @RequestBody RecurringVersionRequest body) {
        return resume.handle(id, body.version());
    }

    @PostMapping("/{id}/archive")
    @UseCaseEndpoint(ArchiveRecurringOrderUseCase.class)
    RecurringViews.RecurringOrderView archive(@PathVariable UUID id, @Valid @RequestBody RecurringVersionRequest body) {
        return archive.handle(id, body.version());
    }

    @GetMapping("/{id}/preview")
    @UseCaseEndpoint(PreviewRecurringOrderUseCase.class)
    RecurringViews.PreviewView preview(
            @PathVariable UUID id, @RequestParam(defaultValue = "7") @Min(1) @Max(62) int days) {
        return preview.handle(id, days);
    }
}
