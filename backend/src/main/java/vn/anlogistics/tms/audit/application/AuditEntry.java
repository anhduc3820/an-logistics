package vn.anlogistics.tms.audit.application;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/** Một dòng nhật ký thao tác trả cho người tra cứu (thuật ngữ AuditEntry, tab 2). Không kèm IP và user agent. */
public record AuditEntry(
        long id,
        Instant occurredAt,
        @Nullable UUID actorUserId,
        List<String> actorRoles,
        String action,
        String entityType,
        @Nullable UUID entityId,
        @Schema(implementation = Object.class) @Nullable JsonNode before,
        @Schema(implementation = Object.class) @Nullable JsonNode after,
        @Nullable String reasonCode,
        @Nullable String reasonText,
        @Nullable String requestId) {

    public AuditEntry {
        actorRoles = List.copyOf(actorRoles);
    }
}
