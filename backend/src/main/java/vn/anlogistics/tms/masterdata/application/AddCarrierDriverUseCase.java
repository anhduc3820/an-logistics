package vn.anlogistics.tms.masterdata.application;

import java.time.Clock;
import java.util.List;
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
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-07: thêm tài xế gợi ý của nhà xe thuê ngoài ({@code POST /carriers/{id}/drivers}). */
@Component
public class AddCarrierDriverUseCase {

    public record Command(
            UUID carrierId, String fullName, @Nullable String phone) {}

    private final CompanyContext context;
    private final CarrierStore store;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    AddCarrierDriverUseCase(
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
    public ListCarriersUseCase.CarrierDriverView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        store.findById(companyId, cmd.carrierId())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        var row = new CarrierStore.CarrierDriverRow(
                ids.newId(), companyId, cmd.carrierId(), cmd.fullName().trim(), cmd.phone(), null, 0);
        store.insertDriver(row, clock.instant(), actorId);
        events.publishEvent(new AuditRecord(
                companyId,
                "CARRIER_DRIVER_ADDED",
                "Carrier",
                cmd.carrierId(),
                null,
                Map.of("fullName", row.fullName()),
                null,
                null));
        return new ListCarriersUseCase.CarrierDriverView(row.id(), row.fullName(), row.phone());
    }
}
