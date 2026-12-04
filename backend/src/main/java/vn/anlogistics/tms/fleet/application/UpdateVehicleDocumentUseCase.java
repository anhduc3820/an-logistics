package vn.anlogistics.tms.fleet.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.domain.DocumentOwnerType;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentStore;
import vn.anlogistics.tms.fleet.infrastructure.VehicleStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class UpdateVehicleDocumentUseCase {

    public record Command(
            @Nullable String docNo,
            @Nullable LocalDate issuedOn,
            @Nullable LocalDate expiresOn,
            List<String> photoKeys,
            boolean archived,
            long version) {}

    private final CompanyContext context;
    private final VehicleStore vehicles;
    private final ComplianceDocumentStore documents;
    private final ApplicationEventPublisher events;

    UpdateVehicleDocumentUseCase(
            CompanyContext context,
            VehicleStore vehicles,
            ComplianceDocumentStore documents,
            ApplicationEventPublisher events) {
        this.context = context;
        this.vehicles = vehicles;
        this.documents = documents;
        this.events = events;
    }

    @Transactional
    @RequiresPermission(Permission.FLEET_WRITE)
    public ComplianceDocumentDto handle(UUID vehicleId, UUID docId, Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        if (vehicles.findById(companyId, vehicleId).isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }
        var before = documents
                .findById(companyId, DocumentOwnerType.VEHICLE.name(), vehicleId, docId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        if (cmd.issuedOn() != null && cmd.expiresOn() != null && cmd.issuedOn().isAfter(cmd.expiresOn())) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("expiresOn", "INVALID_RANGE", "Ngày hết hạn phải sau ngày cấp")));
        }
        var after = documents.update(
                companyId,
                DocumentOwnerType.VEHICLE.name(),
                vehicleId,
                docId,
                actorId,
                new ComplianceDocumentStore.UpdateInput(
                        cmd.docNo(),
                        cmd.issuedOn(),
                        cmd.expiresOn(),
                        List.of(),
                        null,
                        cmd.photoKeys() == null ? List.of() : cmd.photoKeys(),
                        cmd.archived(),
                        cmd.version()));
        events.publishEvent(new AuditRecord(
                companyId,
                "VEHICLE_DOCUMENT_UPDATED",
                "ComplianceDocument",
                after.id(),
                Map.of(
                        "expiresOn",
                        before.expiresOn() == null ? "" : before.expiresOn().toString(),
                        "archived",
                        before.archivedAt() != null),
                Map.of(
                        "expiresOn",
                        after.expiresOn() == null ? "" : after.expiresOn().toString(),
                        "archived",
                        after.archivedAt() != null),
                null,
                null));
        return ComplianceDocumentDto.from(after);
    }
}
