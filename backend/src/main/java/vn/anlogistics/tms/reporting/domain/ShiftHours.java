package vn.anlogistics.tms.reporting.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessTime;

/**
 * Giờ làm của một ca so với kiểu ca trong {@code shift.types} (Đ-48 điểm 6). Chỉ để HCNS đối chiếu chấm công,
 * không tính lương.
 */
public final class ShiftHours {

    private static final long DAY_MINUTES = 24 * 60L;

    /** Kiểu ca; {@code end} nhỏ hơn hoặc bằng {@code start} nghĩa là ca qua nửa đêm. */
    public record ShiftType(String code, LocalTime start, LocalTime end, int breakMinutes) {

        /** Số phút làm chuẩn: độ dài ca trừ giờ nghỉ. */
        public long standardMinutes() {
            long span = Duration.between(start, end).toMinutes();
            if (span <= 0) {
                span += DAY_MINUTES;
            }
            return Math.max(0, span - breakMinutes);
        }
    }

    /** Kết quả của một ca; ca còn mở chưa có giờ đóng nên không có số phút. */
    public record Result(
            ShiftType type,
            @Nullable Long workedMinutes,
            @Nullable Long overtimeMinutes) {}

    private ShiftHours() {}

    /** Xếp ca vào kiểu có giờ bắt đầu gần giờ mở ca nhất (vòng 24 giờ), nên mọi ca đều có kiểu. */
    public static ShiftType classify(Instant startedAt, List<ShiftType> types) {
        LocalTime opened = startedAt.atZone(BusinessTime.BUSINESS_ZONE).toLocalTime();
        ShiftType best = types.getFirst();
        long bestGap = Long.MAX_VALUE;
        for (var type : types) {
            long gap = circularGap(opened, type.start());
            if (gap < bestGap) {
                bestGap = gap;
                best = type;
            }
        }
        return best;
    }

    /** Giờ làm thực = (đóng − mở) − nghỉ; vượt chuẩn = phần dương của giờ làm thực − chuẩn ca. */
    public static Result of(Instant startedAt, @Nullable Instant endedAt, List<ShiftType> types) {
        var type = classify(startedAt, types);
        if (endedAt == null) {
            return new Result(type, null, null);
        }
        long worked = Math.max(0, Duration.between(startedAt, endedAt).toMinutes() - type.breakMinutes());
        return new Result(type, worked, Math.max(0, worked - type.standardMinutes()));
    }

    private static long circularGap(LocalTime a, LocalTime b) {
        long diff = Math.abs(Duration.between(a, b).toMinutes());
        return Math.min(diff, DAY_MINUTES - diff);
    }
}
