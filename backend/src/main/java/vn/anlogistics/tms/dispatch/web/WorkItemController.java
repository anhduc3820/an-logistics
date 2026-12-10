package vn.anlogistics.tms.dispatch.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.dispatch.application.AssignWorkItemUseCase;
import vn.anlogistics.tms.dispatch.application.CloseWorkItemUseCase;
import vn.anlogistics.tms.dispatch.application.ListWorkItemsUseCase;
import vn.anlogistics.tms.dispatch.application.ResolveReturnUseCase;
import vn.anlogistics.tms.dispatch.application.WorkItemViews;
import vn.anlogistics.tms.dispatch.domain.WorkItemStatus;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Việc cần xử lý (DSP-03). */
@RestController
@RequestMapping("/api/v1/work-items")
class WorkItemController {

    record AssignWorkItemRequest(@NotNull Long version) {}

    record CloseWorkItemRequest(
            @NotBlank @Size(max = 1000) String resolutionNote,
            @NotNull Long version) {}

    record ResolveReturnRequest(
            ResolveReturnUseCase.@NotNull Mode mode,
            @Nullable UUID deliveryLocationId,
            @NotNull Long version) {}

    private final ListWorkItemsUseCase listWorkItems;
    private final ResolveReturnUseCase resolveReturn;
    private final AssignWorkItemUseCase assignWorkItem;
    private final CloseWorkItemUseCase closeWorkItem;

    WorkItemController(
            ListWorkItemsUseCase listWorkItems,
            AssignWorkItemUseCase assignWorkItem,
            CloseWorkItemUseCase closeWorkItem,
            ResolveReturnUseCase resolveReturn) {
        this.resolveReturn = resolveReturn;
        this.listWorkItems = listWorkItems;
        this.assignWorkItem = assignWorkItem;
        this.closeWorkItem = closeWorkItem;
    }

    @GetMapping
    @UseCaseEndpoint(ListWorkItemsUseCase.class)
    PageResult<WorkItemViews.WorkItemView> list(
            @RequestParam(required = false) @Nullable WorkItemStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return listWorkItems.handle(status, page, size);
    }

    @PostMapping("/{id}/assign")
    @UseCaseEndpoint(AssignWorkItemUseCase.class)
    WorkItemViews.WorkItemView assign(@PathVariable UUID id, @Valid @RequestBody AssignWorkItemRequest body) {
        return assignWorkItem.handle(new AssignWorkItemUseCase.Command(id, body.version()));
    }

    @PostMapping("/{id}/close")
    @UseCaseEndpoint(CloseWorkItemUseCase.class)
    WorkItemViews.WorkItemView close(@PathVariable UUID id, @Valid @RequestBody CloseWorkItemRequest body) {
        return closeWorkItem.handle(new CloseWorkItemUseCase.Command(id, body.resolutionNote(), body.version()));
    }

    @PostMapping("/{id}/resolve-return")
    @UseCaseEndpoint(ResolveReturnUseCase.class)
    WorkItemViews.WorkItemView resolveReturn(@PathVariable UUID id, @Valid @RequestBody ResolveReturnRequest body) {
        return resolveReturn.handle(
                new ResolveReturnUseCase.Command(id, body.mode(), body.deliveryLocationId(), body.version()));
    }
}
