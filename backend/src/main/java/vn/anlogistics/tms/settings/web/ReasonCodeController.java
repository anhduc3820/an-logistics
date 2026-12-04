package vn.anlogistics.tms.settings.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import vn.anlogistics.tms.settings.application.CreateReasonCodeUseCase;
import vn.anlogistics.tms.settings.application.ListReasonCodesUseCase;
import vn.anlogistics.tms.settings.application.UpdateReasonCodeUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** PLT-05: danh mục lý do theo 11 nhóm (tab 4 § Nền tảng). */
@RestController
@RequestMapping("/api/v1/reason-codes")
class ReasonCodeController {

    private final ListReasonCodesUseCase listReasonCodes;
    private final CreateReasonCodeUseCase createReasonCode;
    private final UpdateReasonCodeUseCase updateReasonCode;

    ReasonCodeController(
            ListReasonCodesUseCase listReasonCodes,
            CreateReasonCodeUseCase createReasonCode,
            UpdateReasonCodeUseCase updateReasonCode) {
        this.listReasonCodes = listReasonCodes;
        this.createReasonCode = createReasonCode;
        this.updateReasonCode = updateReasonCode;
    }

    record CreateReasonCodeRequest(
            @NotBlank @Size(max = 40) String groupCode,
            @NotBlank @Size(max = 60) String code,
            @NotBlank @Size(max = 200) String label,
            boolean requiresPhoto,
            boolean requiresNote,
            short sortOrder) {}

    record UpdateReasonCodeRequest(
            @NotBlank @Size(max = 200) String label,
            boolean requiresPhoto,
            boolean requiresNote,
            short sortOrder,
            boolean archived,
            @NotNull Long version) {}

    @GetMapping
    @UseCaseEndpoint(ListReasonCodesUseCase.class)
    List<ListReasonCodesUseCase.ReasonCodeView> list(@RequestParam(required = false) @Nullable String group) {
        return listReasonCodes.handle(group);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @UseCaseEndpoint(CreateReasonCodeUseCase.class)
    ListReasonCodesUseCase.ReasonCodeView create(@Valid @RequestBody CreateReasonCodeRequest body) {
        return createReasonCode.handle(new CreateReasonCodeUseCase.Command(
                body.groupCode(),
                body.code(),
                body.label(),
                body.requiresPhoto(),
                body.requiresNote(),
                body.sortOrder()));
    }

    @PutMapping("/{id}")
    @UseCaseEndpoint(UpdateReasonCodeUseCase.class)
    ListReasonCodesUseCase.ReasonCodeView update(
            @PathVariable UUID id, @Valid @RequestBody UpdateReasonCodeRequest body) {
        return updateReasonCode.handle(new UpdateReasonCodeUseCase.Command(
                id,
                body.label(),
                body.requiresPhoto(),
                body.requiresNote(),
                body.sortOrder(),
                body.archived(),
                body.version()));
    }
}
