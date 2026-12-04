package vn.anlogistics.tms.settings.application;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.settings.domain.ReasonGroup;
import vn.anlogistics.tms.settings.infrastructure.SettingsStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** PLT-05: thêm mã lý do mới vào một nhóm ({@code POST /reason-codes}). */
@Component
public class CreateReasonCodeUseCase {

    public record Command(
            String groupCode,
            String code,
            String label,
            boolean requiresPhoto,
            boolean requiresNote,
            short sortOrder) {}

    private final CompanyContext context;
    private final SettingsStore store;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    CreateReasonCodeUseCase(
            CompanyContext context,
            SettingsStore store,
            IdGenerator ids,
            ApplicationEventPublisher events,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.ids = ids;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.SETTINGS_MANAGE)
    @Transactional
    public ListReasonCodesUseCase.ReasonCodeView handle(Command command) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var group = ReasonGroup.parse(command.groupCode());
        var normalizedCode = command.code().trim().toUpperCase(Locale.ROOT);
        if (store.reasonCodeExists(companyId, group.name(), normalizedCode)) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("code", "DUPLICATE_REASON_CODE", "Mã lý do đã tồn tại trong nhóm")));
        }

        var id = ids.newId();
        var now = clock.instant();
        store.insertReasonCode(
                id,
                companyId,
                group.name(),
                normalizedCode,
                command.label().trim(),
                command.requiresPhoto(),
                command.requiresNote(),
                command.sortOrder(),
                now,
                actorId);

        events.publishEvent(new AuditRecord(
                companyId,
                "REASON_CODE_CREATED",
                "ReasonCode",
                id,
                null,
                Map.of(
                        "groupCode",
                        group.name(),
                        "code",
                        normalizedCode,
                        "label",
                        command.label().trim()),
                null,
                null));

        return new ListReasonCodesUseCase.ReasonCodeView(
                id,
                group.name(),
                normalizedCode,
                command.label().trim(),
                command.requiresPhoto(),
                command.requiresNote(),
                command.sortOrder(),
                null,
                0);
    }
}
