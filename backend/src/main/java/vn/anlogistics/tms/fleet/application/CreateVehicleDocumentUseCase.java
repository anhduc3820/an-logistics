package vn.anlogistics.tms.fleet.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.domain.DocumentOwnerType;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentStore;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentTypeStore;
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
public class CreateVehicleDocumentUseCase {

    public record Command(
            String docType,
            @Nullable String docNo,
            @Nullable LocalDate issuedOn,
            @Nullable LocalDate expiresOn,
            List<String> photoKeys) {}

    private final CompanyContext context;
    private final VehicleStore vehicles;
    private final ComplianceDocumentTypeStore docTypes;
    private final ComplianceDocumentStore documents;
    private final ApplicationEventPublisher events;

    CreateVehicleDocumentUseCase(
            CompanyContext context,
            VehicleStore vehicles,
            ComplianceDocumentTypeStore docTypes,
            ComplianceDocumentStore documents,
            ApplicationEventPublisher events) {
        this.context = context;
        this.vehicles = vehicles;
        this.docTypes = docTypes;
        this.documents = documents;
        this.events = events;
    }

    @Transactional
    @RequiresPermission(Permission.FLEET_WRITE)
    public ComplianceDocumentDto handle(UUID vehicleId, Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        if (vehicles.findById(companyId, vehicleId).isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }
        var docTypeCode = cmd.docType().trim().toUpperCase(Locale.ROOT);
        var docType = docTypes.findByCode(companyId, docTypeCode)
                .filter(t -> DocumentOwnerType.VEHICLE.name().equals(t.ownerType()))
                .orElseThrow(() -> new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation("docType", "INVALID_DOC_TYPE", "Loại giấy tờ xe không tồn tại"))));
        if (docType.hasExpiry() && cmd.expiresOn() == null) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("expiresOn", "REQUIRED", "Loại giấy tờ này bắt buộc có ngày hết hạn")));
        }
        if (cmd.issuedOn() != null && cmd.expiresOn() != null && cmd.issuedOn().isAfter(cmd.expiresOn())) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("expiresOn", "INVALID_RANGE", "Ngày hết hạn phải sau ngày cấp")));
        }
        var row = documents.create(
                companyId,
                actorId,
                new ComplianceDocumentStore.CreateInput(
                        DocumentOwnerType.VEHICLE.name(),
                        vehicleId,
                        docTypeCode,
                        cmd.docNo(),
                        cmd.issuedOn(),
                        cmd.expiresOn(),
                        List.of(),
                        null,
                        cmd.photoKeys() == null ? List.of() : cmd.photoKeys()));
        events.publishEvent(new AuditRecord(
                companyId,
                "VEHICLE_DOCUMENT_CREATED",
                "ComplianceDocument",
                row.id(),
                null,
                Map.of(
                        "vehicleId", vehicleId.toString(),
                        "docType", row.docType(),
                        "expiresOn",
                                row.expiresOn() == null ? "" : row.expiresOn().toString()),
                null,
                null));
        return ComplianceDocumentDto.from(row);
    }
}
