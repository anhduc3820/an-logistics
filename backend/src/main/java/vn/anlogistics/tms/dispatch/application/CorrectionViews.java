package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.dispatch.domain.CorrectionField;
import vn.anlogistics.tms.dispatch.domain.CorrectionStatus;
import vn.anlogistics.tms.dispatch.infrastructure.CorrectionStore;

/** DTO lần sửa số liệu sau hoàn thành (BR-22). */
public final class CorrectionViews {

    public record CorrectionView(
            UUID id,
            UUID tripId,
            String tripCode,
            @Nullable UUID stopId,
            CorrectionField field,
            @Nullable String oldValue,
            String newValue,
            @Nullable BigDecimal deviationPct,
            String reasonCode,
            @Nullable String reasonText,
            CorrectionStatus status,
            UUID createdBy,
            Instant createdAt,
            @Nullable UUID decidedBy,
            @Nullable Instant decidedAt,
            @Nullable String decisionNote,
            long version) {

        static CorrectionView of(CorrectionStore.Row row) {
            return new CorrectionView(
                    row.id(),
                    row.tripId(),
                    row.tripCode(),
                    row.stopId(),
                    row.field(),
                    row.oldValue(),
                    row.newValue(),
                    row.deviationPct(),
                    row.reasonCode(),
                    row.reasonText(),
                    row.status(),
                    row.createdBy(),
                    row.createdAt(),
                    row.decidedBy(),
                    row.decidedAt(),
                    row.decisionNote(),
                    row.version());
        }
    }

    private CorrectionViews() {}
}
