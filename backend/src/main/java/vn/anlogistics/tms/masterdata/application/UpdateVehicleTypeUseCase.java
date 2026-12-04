package vn.anlogistics.tms.masterdata.application;

import java.math.BigDecimal;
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
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** MDM-01: cập nhật hoặc lưu trữ loại xe ({@code PUT /vehicle-types/{id}}). */
@Component
public class UpdateVehicleTypeUseCase {

    public record Command(
            UUID id,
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
            List<String> equipment,
            boolean archived,
            long expectedVersion) {
        public Command {
            equipment = equipment == null ? List.of() : List.copyOf(equipment);
        }
    }

    private final CompanyContext context;
    private final VehicleTypeStore store;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    UpdateVehicleTypeUseCase(
            CompanyContext context, VehicleTypeStore store, ApplicationEventPublisher events, Clock clock) {
        this.context = context;
        this.store = store;
        this.events = events;
        this.clock = clock;
    }

    @RequiresPermission(Permission.FLEET_WRITE)
    @Transactional
    public ListVehicleTypesUseCase.VehicleTypeView handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var existing = store.findById(companyId, cmd.id())
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND, List.of()));
        if (existing.version() != cmd.expectedVersion()) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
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
        if (store.codeExists(companyId, code, cmd.id())) {
            throw new BusinessRuleViolation(
                    ErrorCode.DUPLICATE,
                    List.of(new FieldViolation("code", "DUPLICATE_CODE", "Mã loại xe đã tồn tại")));
        }

        var now = clock.instant();
        Instant archivedAt = cmd.archived() ? (existing.archivedAt() == null ? now : existing.archivedAt()) : null;
        var updatedRow = new VehicleTypeStore.VehicleTypeRow(
                existing.id(),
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
                archivedAt,
                existing.version() + 1);
        if (store.update(updatedRow, cmd.expectedVersion(), now, actorId) == 0) {
            throw new BusinessRuleViolation(ErrorCode.VERSION_CONFLICT, List.of());
        }
        events.publishEvent(new AuditRecord(
                companyId,
                "VEHICLE_TYPE_UPDATED",
                "VehicleType",
                existing.id(),
                Map.of("code", existing.code(), "name", existing.name(), "archived", existing.archivedAt() != null),
                Map.of("code", updatedRow.code(), "name", updatedRow.name(), "archived", archivedAt != null),
                null,
                null));
        return ListVehicleTypesUseCase.VehicleTypeView.from(updatedRow);
    }
}
