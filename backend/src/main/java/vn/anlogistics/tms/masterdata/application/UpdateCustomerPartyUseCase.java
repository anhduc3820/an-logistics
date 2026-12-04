package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.time.Instant;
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
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-04: cập nhật bên gửi/nhận ({@code PUT /customers/{customerId}/parties/{partyId}}). */
@Component
public class UpdateCustomerPartyUseCase {

    public record Command(
            UUID customerId,
            UUID partyId,
            @Nullable String code,
            String name,
            String kind,
            @Nullable String contactName,
            @Nullable String contactPhone,
            boolean archived,
            long expectedVersion) {}

    private final CompanyContext context;
    private final CustomerStore store;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    UpdateCustomerPartyUseCase(
            CompanyContext context, CustomerStore store, ApplicationEventPublisher events, Clock clock) {
        this.context = context;
        this.store = store;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.MASTERDATA_WRITE)
    @Transactional
    public ListCustomerPartiesUseCase.PartyView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var existing = store.findParty(companyId, cmd.customerId(), cmd.partyId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        if (existing.version() != cmd.expectedVersion()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        var kind = PartyKind.parse(cmd.kind());
        var now = clock.instant();
        Instant archivedAt = cmd.archived() ? (existing.archivedAt() == null ? now : existing.archivedAt()) : null;
        var updated = new CustomerStore.PartyRow(
                existing.id(),
                companyId,
                cmd.customerId(),
                cmd.code() == null ? null : cmd.code().trim(),
                cmd.name().trim(),
                kind.name(),
                cmd.contactName(),
                cmd.contactPhone(),
                archivedAt,
                existing.version() + 1);
        if (store.updateParty(updated, cmd.expectedVersion(), now, actorId) == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        events.publishEvent(new AuditRecord(
                companyId,
                "PARTY_UPDATED",
                "Party",
                existing.id(),
                Map.of("name", existing.name(), "archived", existing.archivedAt() != null),
                Map.of("name", updated.name(), "archived", archivedAt != null),
                null,
                null));
        return ListCustomerPartiesUseCase.PartyView.from(updated);
    }
}
