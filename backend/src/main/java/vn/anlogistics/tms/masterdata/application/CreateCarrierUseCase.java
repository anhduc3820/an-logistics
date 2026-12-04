package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-07: tạo nhà xe thuê ngoài ({@code POST /carriers}). */
@Component
public class CreateCarrierUseCase {

    public record Command(
            String code,
            String name,
            @Nullable String taxCode,
            @Nullable String contactName,
            @Nullable String contactPhone) {}

    private final CompanyContext context;
    private final CarrierStore store;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    CreateCarrierUseCase(
            CompanyContext context,
            CarrierStore store,
            IdGenerator ids,
            ApplicationEventPublisher events,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.ids = ids;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.CARRIER_WRITE)
    @Transactional
    public ListCarriersUseCase.CarrierView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var code = cmd.code().trim().toUpperCase(Locale.ROOT);
        if (store.codeExists(companyId, code, null)) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE, List.of(new FieldViolation("code", "DUPLICATE_CODE", "Mã nhà xe đã tồn tại")));
        }
        var row = new CarrierStore.CarrierRow(
                ids.newId(),
                companyId,
                code,
                cmd.name().trim(),
                cmd.taxCode(),
                cmd.contactName(),
                cmd.contactPhone(),
                null,
                0);
        store.insert(row, clock.instant(), actorId);
        events.publishEvent(new AuditRecord(
                companyId,
                "CARRIER_CREATED",
                "Carrier",
                row.id(),
                null,
                Map.of("code", row.code(), "name", row.name()),
                null,
                null));
        return new ListCarriersUseCase.CarrierView(
                row.id(),
                row.code(),
                row.name(),
                row.taxCode(),
                row.contactName(),
                row.contactPhone(),
                null,
                0,
                List.of(),
                List.of());
    }
}
