package vn.anlogistics.tms.fleet.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentStore;

public record ComplianceDocumentDto(
        UUID id,
        String ownerType,
        UUID ownerId,
        String docType,
        @Nullable String docNo,
        @Nullable LocalDate issuedOn,
        @Nullable LocalDate expiresOn,
        List<String> licenseClasses,
        @Nullable String licenseScheme,
        List<String> photoKeys,
        @Nullable Short lastReminderDays,
        @Nullable Instant archivedAt,
        Instant createdAt,
        Instant updatedAt,
        long version) {

    public static ComplianceDocumentDto from(ComplianceDocumentStore.Row row) {
        return new ComplianceDocumentDto(
                row.id(),
                row.ownerType(),
                row.ownerId(),
                row.docType(),
                row.docNo(),
                row.issuedOn(),
                row.expiresOn(),
                row.licenseClasses(),
                row.licenseScheme(),
                row.photoKeys(),
                row.lastReminderDays(),
                row.archivedAt(),
                row.createdAt(),
                row.updatedAt(),
                row.version());
    }
}
