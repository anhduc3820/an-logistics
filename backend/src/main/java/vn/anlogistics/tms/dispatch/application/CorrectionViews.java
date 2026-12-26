package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.dispatch.domain.CorrectionField;
import vn.anlogistics.tms.dispatch.domain.CorrectionPolicy;
import vn.anlogistics.tms.dispatch.domain.CorrectionStatus;
import vn.anlogistics.tms.dispatch.infrastructure.CorrectionStore;

/** DTO lần sửa số liệu sau hoàn thành (BR-22). */
public final class CorrectionViews {

    /**
     * @param baseValue giá trị gốc của đại lượng: số km đã chạy hoặc số phút chờ; chỉ có ở câu trả lời của lần đề nghị
     *     và ở các lần sửa còn chờ duyệt
     * @param totalDeviationPct chênh cộng dồn so với giá trị gốc (Đ-69)
     */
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
            long version,
            @Nullable BigDecimal baseValue,
            @Nullable BigDecimal totalDeviationPct) {

        static CorrectionView of(CorrectionStore.Row row) {
            return of(row, null);
        }

        static CorrectionView of(CorrectionStore.Row row, CorrectionPolicy.@Nullable Evaluation evaluation) {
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
                    row.version(),
                    evaluation == null ? null : evaluation.baseValue(),
                    evaluation == null ? null : evaluation.totalDeviationPct());
        }
    }

    private CorrectionViews() {}
}
