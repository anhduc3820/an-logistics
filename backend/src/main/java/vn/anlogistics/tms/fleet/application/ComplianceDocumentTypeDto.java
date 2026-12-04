package vn.anlogistics.tms.fleet.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.fleet.infrastructure.ComplianceDocumentTypeStore;

public record ComplianceDocumentTypeDto(
        UUID id,
        String code,
        String ownerType,
        String name,
        boolean hasExpiry,
        boolean blocksAssignment,
        List<String> appliesToKinds,
        @Nullable Instant archivedAt,
        Instant createdAt,
        Instant updatedAt,
        long version) {

    public static ComplianceDocumentTypeDto from(ComplianceDocumentTypeStore.Row row) {
        return new ComplianceDocumentTypeDto(
                row.id(),
                row.code(),
                row.ownerType(),
                row.name(),
                row.hasExpiry(),
                row.blocksAssignment(),
                row.appliesToKinds(),
                row.archivedAt(),
                row.createdAt(),
                row.updatedAt(),
                row.version());
    }
}
