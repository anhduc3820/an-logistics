package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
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
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-05: tạo hợp đồng khách hàng ({@code POST /contracts}). */
@Component
public class CreateContractUseCase {

    public record Command(
            UUID customerId,
            String code,
            LocalDate validFrom,
            @Nullable LocalDate validTo,
            String periodType,
            short periodAnchorDay,
            String assignmentRule,
            @Nullable String statementTemplate,
            List<String> fileKeys,
            @Nullable String notes) {
        public Command {
            fileKeys = fileKeys == null ? List.of() : List.copyOf(fileKeys);
        }
    }

    private final CompanyContext context;
    private final ContractStore store;
    private final CustomerStore customerStore;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    CreateContractUseCase(
            CompanyContext context,
            ContractStore store,
            CustomerStore customerStore,
            IdGenerator ids,
            ApplicationEventPublisher events,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.customerStore = customerStore;
        this.ids = ids;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.CONTRACT_WRITE)
    @Transactional
    public ListContractsUseCase.ContractView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        customerStore
                .findCustomer(companyId, cmd.customerId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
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
        if (store.codeExists(companyId, code, null)) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("code", "DUPLICATE_CODE", "Mã hợp đồng đã tồn tại")));
        }

        var row = new ContractStore.ContractRow(
                ids.newId(),
                companyId,
                cmd.customerId(),
                code,
                cmd.validFrom(),
                cmd.validTo(),
                periodType.name(),
                cmd.periodAnchorDay(),
                assignmentRule.name(),
                statementTemplate.name(),
                cmd.fileKeys(),
                cmd.notes(),
                null,
                0);
        store.insert(row, clock.instant(), actorId);
        events.publishEvent(new AuditRecord(
                companyId,
                "CONTRACT_CREATED",
                "Contract",
                row.id(),
                null,
                Map.of("code", row.code(), "customerId", row.customerId().toString()),
                null,
                null));
        return ListContractsUseCase.ContractView.from(row, BusinessTime.today(clock));
    }
}
