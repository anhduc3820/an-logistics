package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.domain.AssignmentRule;
import vn.anlogistics.tms.masterdata.domain.PeriodCalculator;
import vn.anlogistics.tms.masterdata.domain.PeriodType;
import vn.anlogistics.tms.masterdata.domain.StatementTemplateCode;
import vn.anlogistics.tms.masterdata.infrastructure.ContractStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-05: cập nhật hợp đồng ({@code PUT /contracts/{id}}). */
@Component
public class UpdateContractUseCase {

    public record Command(
            UUID id,
            String code,
            LocalDate validFrom,
            @Nullable LocalDate validTo,
            String periodType,
            short periodAnchorDay,
            String assignmentRule,
            @Nullable String statementTemplate,
            List<String> fileKeys,
            @Nullable String notes,
            boolean archived,
            long expectedVersion) {
        public Command {
            fileKeys = fileKeys == null ? List.of() : List.copyOf(fileKeys);
        }
    }

    private final CompanyContext context;
    private final ContractStore store;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    UpdateContractUseCase(CompanyContext context, ContractStore store, ApplicationEventPublisher events, Clock clock) {
        this.context = context;
        this.store = store;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.CONTRACT_WRITE)
    @Transactional
    public ListContractsUseCase.ContractView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var existing = store.findById(companyId, cmd.id())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        if (existing.version() != cmd.expectedVersion()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        if (cmd.validTo() != null && cmd.validTo().isBefore(cmd.validFrom())) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("validTo", "INVALID_RANGE", "Ngày hết hạn phải sau ngày hiệu lực")));
        }
        var periodType = PeriodType.parse(cmd.periodType());
        PeriodCalculator.validateAnchorDay(periodType, cmd.periodAnchorDay());
        var assignmentRule = AssignmentRule.parse(cmd.assignmentRule());
        var statementTemplate = StatementTemplateCode.parse(cmd.statementTemplate());
        var code = cmd.code().trim().toUpperCase(Locale.ROOT);
        if (store.codeExists(companyId, code, cmd.id())) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("code", "DUPLICATE_CODE", "Mã hợp đồng đã tồn tại")));
        }

        var now = clock.instant();
        Instant archivedAt = cmd.archived() ? (existing.archivedAt() == null ? now : existing.archivedAt()) : null;
        var updated = new ContractStore.ContractRow(
                existing.id(),
                companyId,
                existing.customerId(),
                code,
                cmd.validFrom(),
                cmd.validTo(),
                periodType.name(),
                cmd.periodAnchorDay(),
                assignmentRule.name(),
                statementTemplate.name(),
                cmd.fileKeys(),
                cmd.notes(),
                archivedAt,
                existing.version() + 1);
        if (store.update(updated, cmd.expectedVersion(), now, actorId) == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        events.publishEvent(new AuditRecord(
                companyId,
                "CONTRACT_UPDATED",
                "Contract",
                existing.id(),
                Map.of("code", existing.code(), "archived", existing.archivedAt() != null),
                Map.of("code", updated.code(), "archived", archivedAt != null),
                null,
                null));
        return ListContractsUseCase.ContractView.from(updated, BusinessTime.today(clock));
    }
}
