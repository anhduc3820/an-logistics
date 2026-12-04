package vn.anlogistics.tms.fleet.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentTypeStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

@Component
public class UpdateComplianceDocumentTypeUseCase {

    private final CompanyContext context;
    private final ComplianceDocumentTypeStore store;
    private final ApplicationEventPublisher events;

    UpdateComplianceDocumentTypeUseCase(
            CompanyContext context, ComplianceDocumentTypeStore store, ApplicationEventPublisher events) {
        this.context = context;
        this.store = store;
        this.events = events;
    }

    public record Command(
            String name,
            boolean hasExpiry,
            boolean blocksAssignment,
            List<String> appliesToKinds,
            boolean archived,
            long version) {}

    @Transactional
    @RequiresPermission(Permission.FLEET_WRITE)
    public ComplianceDocumentTypeDto handle(UUID id, Command cmd) {
        var companyId = context.requireCompanyId();
        var actorId = context.currentActor().map(Actor::userId).orElseThrow();
        var before = store.findById(companyId, id).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var kinds = CreateComplianceDocumentTypeUseCase.normalizeKinds(cmd.appliesToKinds());
        var after = store.update(
                companyId,
                id,
                actorId,
                new ComplianceDocumentTypeStore.UpdateInput(
                        cmd.name().trim(),
                        cmd.hasExpiry(),
                        cmd.blocksAssignment(),
                        kinds,
                        cmd.archived(),
                        cmd.version()));
        events.publishEvent(new AuditRecord(
                companyId,
                "COMPLIANCE_DOC_TYPE_UPDATED",
                "ComplianceDocumentType",
                after.id(),
                Map.of(
                        "name", before.name(),
                        "hasExpiry", before.hasExpiry(),
                        "blocksAssignment", before.blocksAssignment(),
                        "archived", before.archivedAt() != null),
                Map.of(
                        "name", after.name(),
                        "hasExpiry", after.hasExpiry(),
                        "blocksAssignment", after.blocksAssignment(),
                        "archived", after.archivedAt() != null),
                null,
                null));
        return ComplianceDocumentTypeDto.from(after);
    }
}
