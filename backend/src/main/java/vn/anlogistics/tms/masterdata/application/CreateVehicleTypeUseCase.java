package vn.anlogistics.tms.masterdata.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.masterdata.domain.BodyType;
import vn.anlogistics.tms.masterdata.domain.VehicleKind;
import vn.anlogistics.tms.masterdata.domain.VehicleTypePolicy;
import vn.anlogistics.tms.masterdata.infrastructure.VehicleTypeStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.IdGenerator;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-01: tạo mới loại xe ({@code POST /vehicle-types}). */
@Component
public class CreateVehicleTypeUseCase {

    public record Command(
            String code,
            String name,
            String kind,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Short palletCapacity,
            @Nullable BigDecimal innerLengthM,
            @Nullable BigDecimal innerWidthM,
            @Nullable BigDecimal innerHeightM,
            @Nullable String bodyType,
            List<String> equipment) {
        public Command {
            equipment = equipment == null ? List.of() : List.copyOf(equipment);
        }
    }

    private final CompanyContext context;
    private final VehicleTypeStore store;
    private final IdGenerator ids;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    CreateVehicleTypeUseCase(
            CompanyContext context,
            VehicleTypeStore store,
            IdGenerator ids,
            ApplicationEventPublisher events,
            Clock clock) {
        this.context = context;
        this.store = store;
        this.ids = ids;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.FLEET_WRITE)
    @Transactional
    public ListVehicleTypesUseCase.VehicleTypeView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var kind = VehicleKind.parse(cmd.kind());
        var body = BodyType.parseOptional(cmd.bodyType());
        VehicleTypePolicy.validateMetrics(
                cmd.payloadKg(),
                cmd.grossWeightKg(),
                cmd.volumeM3(),
                cmd.palletCapacity(),
                cmd.innerLengthM(),
                cmd.innerWidthM(),
                cmd.innerHeightM());
        var code = cmd.code().trim().toUpperCase(Locale.ROOT);
        if (store.codeExists(companyId, code, null)) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("code", "DUPLICATE_CODE", "Mã loại xe đã tồn tại")));
        }

        var row = new VehicleTypeStore.VehicleTypeRow(
                ids.newId(),
                companyId,
                code,
                cmd.name().trim(),
                kind.name(),
                cmd.payloadKg(),
                cmd.grossWeightKg(),
                cmd.volumeM3(),
                cmd.palletCapacity(),
                cmd.innerLengthM(),
                cmd.innerWidthM(),
                cmd.innerHeightM(),
                body == null ? null : body.name(),
                cmd.equipment(),
                null,
                0);
        store.insert(row, clock.instant(), actorId);
        events.publishEvent(new AuditRecord(
                companyId,
                "VEHICLE_TYPE_CREATED",
                "VehicleType",
                row.id(),
                null,
                Map.of("code", row.code(), "name", row.name(), "kind", row.kind()),
                null,
                null));
        return ListVehicleTypesUseCase.VehicleTypeView.from(row);
    }
}
