package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.domain.PartyKind;
import vn.anlogistics.tms.masterdata.infrastructure.CustomerStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-04: thêm bên gửi/nhận thuộc đúng một khách hàng ({@code POST /customers/{id}/parties}). */
@Component
public class CreateCustomerPartyUseCase {

    public record Command(
            UUID customerId,
            @Nullable String code,
            String name,
            String kind,
            @Nullable String contactName,
            @Nullable String contactPhone) {}

    private final CompanyContext context;
    private final CustomerStore store;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    CreateCustomerPartyUseCase(
            CompanyContext context,
            CustomerStore store,
            IdGenerator ids,
            ApplicationEventPublisher events,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.ids = ids;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.MASTERDATA_WRITE)
    @Transactional
    public ListCustomerPartiesUseCase.PartyView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        store.findCustomer(companyId, cmd.customerId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        var kind = PartyKind.parse(cmd.kind());

        var row = new CustomerStore.PartyRow(
                ids.newId(),
                companyId,
                cmd.customerId(),
                cmd.code() == null ? null : cmd.code().trim(),
                cmd.name().trim(),
                kind.name(),
                cmd.contactName(),
                cmd.contactPhone(),
                null,
                0);
        store.insertParty(row, clock.instant(), actorId);
        events.publishEvent(new AuditRecord(
                companyId,
                "PARTY_CREATED",
                "Party",
                row.id(),
                null,
                Map.of("customerId", cmd.customerId().toString(), "name", row.name(), "kind", row.kind()),
                null,
                null));
        return ListCustomerPartiesUseCase.PartyView.from(row);
    }
}
