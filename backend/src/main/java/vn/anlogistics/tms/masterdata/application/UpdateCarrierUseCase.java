package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.infrastructure.CarrierStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-07: cập nhật nhà xe thuê ngoài ({@code PUT /carriers/{id}}). */
@Component
public class UpdateCarrierUseCase {

    public record Command(
            UUID id,
            String code,
            String name,
            @Nullable String taxCode,
            @Nullable String contactName,
            @Nullable String contactPhone,
            boolean archived,
            long expectedVersion) {}

    private final CompanyContext context;
    private final CarrierStore store;
    private final ListCarriersUseCase mapper;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    UpdateCarrierUseCase(
            CompanyContext context,
            CarrierStore store,
            ListCarriersUseCase mapper,
            ApplicationEventPublisher events,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.mapper = mapper;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.CARRIER_WRITE)
    @Transactional
    public ListCarriersUseCase.CarrierView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var existing = store.findById(companyId, cmd.id())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        if (existing.version() != cmd.expectedVersion()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        var code = cmd.code().trim().toUpperCase(Locale.ROOT);
        if (store.codeExists(companyId, code, cmd.id())) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE, List.of(new FieldViolation("code", "DUPLICATE_CODE", "Mã nhà xe đã tồn tại")));
        }
        var now = clock.instant();
        Instant archivedAt = cmd.archived() ? (existing.archivedAt() == null ? now : existing.archivedAt()) : null;
        var updated = new CarrierStore.CarrierRow(
                existing.id(),
                companyId,
                code,
                cmd.name().trim(),
                cmd.taxCode(),
                cmd.contactName(),
                cmd.contactPhone(),
                archivedAt,
                existing.version() + 1);
        if (store.update(updated, cmd.expectedVersion(), now, actorId) == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        events.publishEvent(new AuditRecord(
                companyId,
                "CARRIER_UPDATED",
                "Carrier",
                existing.id(),
                Map.of("code", existing.code(), "archived", existing.archivedAt() != null),
                Map.of("code", updated.code(), "archived", archivedAt != null),
                null,
                null));
        return mapper.toView(companyId, updated);
    }
}
