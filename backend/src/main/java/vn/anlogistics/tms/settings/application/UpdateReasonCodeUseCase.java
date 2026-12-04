package vn.anlogistics.tms.settings.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settings.infrastructure.SettingsStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-05: sửa hoặc lưu trữ mã lý do ({@code PUT /reason-codes/{id}}). */
@Component
public class UpdateReasonCodeUseCase {

    public record Command(
            UUID id,
            String label,
            boolean requiresPhoto,
            boolean requiresNote,
            short sortOrder,
            boolean archived,
            long expectedVersion) {}

    private final CompanyContext context;
    private final SettingsStore store;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    UpdateReasonCodeUseCase(
            CompanyContext context, SettingsStore store, ApplicationEventPublisher events, Clock clock) {
        this.context = context;
        this.store = store;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.SETTINGS_MANAGE)
    @Transactional
    public ListReasonCodesUseCase.ReasonCodeView handle(Command command) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var existing = store.findReasonCode(companyId, command.id())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        if (existing.version() != command.expectedVersion()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }

        var now = clock.instant();
        Instant archivedAt = command.archived() ? (existing.archivedAt() == null ? now : existing.archivedAt()) : null;
        int updated = store.updateReasonCode(
                companyId,
                command.id(),
                command.label().trim(),
                command.requiresPhoto(),
                command.requiresNote(),
                command.sortOrder(),
                archivedAt,
                command.expectedVersion(),
                now,
                actorId);
        if (updated == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }

        events.publishEvent(new AuditRecord(
                companyId,
                "REASON_CODE_UPDATED",
                "ReasonCode",
                command.id(),
                Map.of("label", existing.label(), "archived", existing.archivedAt() != null),
                Map.of("label", command.label().trim(), "archived", archivedAt != null),
                null,
                null));

        return new ListReasonCodesUseCase.ReasonCodeView(
                existing.id(),
                existing.groupCode(),
                existing.code(),
                command.label().trim(),
                command.requiresPhoto(),
                command.requiresNote(),
                command.sortOrder(),
                archivedAt,
                existing.version() + 1);
    }
}
