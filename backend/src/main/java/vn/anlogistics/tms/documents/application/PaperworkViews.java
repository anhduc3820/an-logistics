package vn.anlogistics.tms.documents.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.documents.domain.PaperworkStatus;
import vn.anlogistics.tms.documents.infrastructure.PaperworkStore;

public final class PaperworkViews {

    private PaperworkViews() {}

    public record PaperworkView(
            UUID orderId,
            @Nullable String orderCode,
            UUID customerId,
            @Nullable UUID driverId,
            PaperworkStatus status,
            boolean returnRequired,
            @Nullable Instant collectedAt,
            @Nullable Instant receivedAt,
            @Nullable Instant returnedAt,
            @Nullable String note,
            long version) {}

    static PaperworkView view(PaperworkStore.Row row, @Nullable String orderCode) {
        return new PaperworkView(
                row.orderId(),
                orderCode,
                row.customerId(),
                row.driverId(),
                row.status(),
                row.returnRequired(),
                row.collectedAt(),
                row.receivedAt(),
                row.returnedAt(),
                row.note(),
                row.version());
    }
}
