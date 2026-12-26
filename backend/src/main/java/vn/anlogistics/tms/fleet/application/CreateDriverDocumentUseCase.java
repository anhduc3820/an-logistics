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
import vn.anlogistics.tms.fleet.domain.LicenseScheme;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentStore;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentTypeStore;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class CreateDriverDocumentUseCase {

    public record Command(
            String docType,
            @Nullable String docNo,
            @Nullable LocalDate issuedOn,
            @Nullable LocalDate expiresOn,
            List<String> licenseClasses,
            @Nullable LicenseScheme licenseScheme,
            List<String> photoKeys) {}

    private final CompanyContext context;
    private final DriverStore drivers;
    private final ComplianceDocumentTypeStore docTypes;
    private final ComplianceDocumentStore documents;
    private final ApplicationEventPublisher events;

    CreateDriverDocumentUseCase(
            CompanyContext context,
            DriverStore drivers,
            ComplianceDocumentTypeStore docTypes,
            ComplianceDocumentStore documents,
            ApplicationEventPublisher events) {
        this.context = context;
        this.drivers = drivers;
        this.docTypes = docTypes;
        this.documents = documents;
        this.events = events;
    }

    @Transactional
    @RequiresPermission(Permission.FLEET_WRITE)
    public ComplianceDocumentDto handle(UUID driverId, Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        if (drivers.findById(companyId, driverId).isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.NOT_FOUND);
        }
        var docTypeCode = cmd.docType().trim().toUpperCase(Locale.ROOT);
        var docType = docTypes.findByCode(companyId, docTypeCode)
                .filter(t -> DocumentOwnerType.DRIVER.name().equals(t.ownerType()))
                .orElseThrow(() -> new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation(
                                "docType", "INVALID_DOC_TYPE", "Loại giấy tờ tài xế không tồn tại"))));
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
        var classes = normalizeLicenseClasses(cmd.licenseClasses());
        if ("DRIVER_LICENSE".equals(docTypeCode)) {
            if (cmd.licenseScheme() == null) {
                throw new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation(
                                "licenseScheme", "REQUIRED", "GPLX bắt buộc chọn chế độ phân hạng")));
            }
            if (classes.isEmpty()) {
                throw new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation("licenseClasses", "REQUIRED", "GPLX bắt buộc có ít nhất một hạng")));
            }
            requireKnownClasses(cmd.licenseScheme(), classes);
        }
        var row = documents.create(
                companyId,
                actorId,
                new ComplianceDocumentStore.CreateInput(
                        DocumentOwnerType.DRIVER.name(),
                        driverId,
                        docTypeCode,
                        cmd.docNo(),
                        cmd.issuedOn(),
                        cmd.expiresOn(),
                        classes,
                        cmd.licenseScheme() == null ? null : cmd.licenseScheme().name(),
                        cmd.photoKeys() == null ? List.of() : cmd.photoKeys()));
        events.publishEvent(new AuditRecord(
                companyId,
                "DRIVER_DOCUMENT_CREATED",
                "ComplianceDocument",
                row.id(),
                null,
                Map.of(
                        "driverId", driverId.toString(),
                        "docType", row.docType(),
                        "expiresOn",
                                row.expiresOn() == null ? "" : row.expiresOn().toString()),
                null,
                null));
        return ComplianceDocumentDto.from(row);
    }

    /** Hạng lạ sẽ không khớp quy tắc nào nên tài xế bị chặn lúc phân công mà không ai biết vì sao (Đ-76). */
    static void requireKnownClasses(LicenseScheme scheme, List<String> classes) {
        var unknown = scheme.unknown(classes);
        if (!unknown.isEmpty()) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "licenseClasses",
                            "INVALID_LICENSE_CLASS",
                            "Hạng GPLX không có trong chế độ phân hạng đã chọn: " + String.join(", ", unknown))));
        }
    }

    static List<String> normalizeLicenseClasses(@Nullable List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        return raw.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
    }
}
