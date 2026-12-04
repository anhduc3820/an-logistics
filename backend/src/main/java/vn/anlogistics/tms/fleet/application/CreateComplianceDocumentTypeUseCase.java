package vn.anlogistics.tms.fleet.application;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.domain.DocumentOwnerType;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentTypeStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class CreateComplianceDocumentTypeUseCase {

    private final CompanyContext context;
    private final ComplianceDocumentTypeStore store;
    private final ApplicationEventPublisher events;

    CreateComplianceDocumentTypeUseCase(
            CompanyContext context, ComplianceDocumentTypeStore store, ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.events = events;
    }

    public record Command(
            String code,
            DocumentOwnerType ownerType,
            String name,
            boolean hasExpiry,
            boolean blocksAssignment,
            List<String> appliesToKinds) {}

    @Transactional
    @RequiresPermission(Permission.FLEET_WRITE)
    public ComplianceDocumentTypeDto handle(Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var code = cmd.code().trim().toUpperCase(Locale.ROOT);
        var name = cmd.name().trim();
        var kinds = normalizeKinds(cmd.appliesToKinds());
        var row = store.create(
                companyId,
                actorId,
                new ComplianceDocumentTypeStore.CreateInput(
                        code, cmd.ownerType().name(), name, cmd.hasExpiry(), cmd.blocksAssignment(), kinds));
        events.publishEvent(new AuditRecord(
                companyId,
                "COMPLIANCE_DOC_TYPE_CREATED",
                "ComplianceDocumentType",
                row.id(),
                null,
                Map.of(
                        "code", row.code(),
                        "ownerType", row.ownerType(),
                        "name", row.name(),
                        "hasExpiry", row.hasExpiry(),
                        "blocksAssignment", row.blocksAssignment()),
                null,
                null));
        return ComplianceDocumentTypeDto.from(row);
    }

    static List<String> normalizeKinds(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        return raw.stream()
                .map(s -> {
                    var k = s.trim().toUpperCase(Locale.ROOT);
                    if (!k.equals("TRUCK") && !k.equals("TRACTOR") && !k.equals("TRAILER")) {
                        throw new BusinessRuleViolation(
                                ErrorCode.VALIDATION_FAILED,
                                List.of(new FieldViolation(
                                        "appliesToKinds",
                                        "INVALID_VEHICLE_KIND",
                                        "Chỉ chấp nhận TRUCK, TRACTOR hoặc TRAILER")));
                    }
                    return k;
                })
                .distinct()
                .toList();
    }
}
