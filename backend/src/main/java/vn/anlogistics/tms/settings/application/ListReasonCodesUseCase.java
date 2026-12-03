package vn.anlogistics.tms.settings.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.settings.domain.ReasonGroup;
import vn.anlogistics.tms.settings.infrastructure.SettingsStore;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** PLT-05: danh mục lý do theo nhóm ({@code GET /reason-codes}), có cache Redis {@code reason-codes}. */
@Component
public class ListReasonCodesUseCase {

    public record ReasonCodeView(
            UUID id,
            String groupCode,
            String code,
            String label,
            boolean requiresPhoto,
            boolean requiresNote,
            short sortOrder,
            @Nullable Instant archivedAt,
            long version) {}

    private final CompanyContext context;
    private final SettingsStore store;

    ListReasonCodesUseCase(CompanyContext context, SettingsStore store) {
        this.context = context;
        this.store = store;
    }

    @AuthenticatedOnly
    public List<ReasonCodeView> handle(@Nullable String groupCode) {
        String normalizedGroup = null;
        if (groupCode != null && !groupCode.isBlank()) {
            normalizedGroup = ReasonGroup.parse(groupCode.trim()).name();
        }
        return store.listReasonCodes(context.requireCompanyId(), normalizedGroup).stream()
                .map(r -> new ReasonCodeView(
                        r.id(),
                        r.groupCode(),
                        r.code(),
                        r.label(),
                        r.requiresPhoto(),
                        r.requiresNote(),
                        r.sortOrder(),
                        r.archivedAt(),
                        r.version()))
                .toList();
    }
}
