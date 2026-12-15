package vn.anlogistics.tms.reporting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.reporting.domain.ShiftHours.ShiftType;

/** RPT-03, Đ-48 điểm 6: giờ ca theo kiểu ca; giờ trong mã là giờ Việt Nam (UTC+7). */
class ShiftHoursTest {

    private static final ShiftType DAY = new ShiftType("DAY", LocalTime.of(8, 0), LocalTime.of(20, 0), 60);
    private static final ShiftType NIGHT = new ShiftType("NIGHT", LocalTime.of(17, 0), LocalTime.of(2, 0), 60);
    private static final List<ShiftType> TYPES = List.of(DAY, NIGHT);

    @Test
    void RPT03_standardMinutesOfNightShiftCrossingMidnight() {
        assertThat(NIGHT.standardMinutes()).isEqualTo(8 * 60);
        assertThat(DAY.standardMinutes()).isEqualTo(11 * 60);
    }

    @Test
    void RPT03_nightShiftCrossingMidnightIsOneShiftOfNightType() {
        // mở 17:05 giờ VN (10:05Z), đóng 02:05 hôm sau (19:05Z): 9 giờ, trừ nghỉ 1 giờ
        var result = ShiftHours.of(Instant.parse("2026-12-14T10:05:00Z"), Instant.parse("2026-12-14T19:05:00Z"), TYPES);

        assertThat(result.type().code()).isEqualTo("NIGHT");
        assertThat(result.workedMinutes()).isEqualTo(8 * 60);
        assertThat(result.overtimeMinutes()).isZero();
    }

    @Test
    void RPT03_overtimeIsWorkedMinusStandardWhenPositive() {
        // ca ngày 08:00–21:30 = 13,5 giờ, trừ nghỉ 12,5 giờ, chuẩn 11 giờ → vượt 1,5 giờ
        var result = ShiftHours.of(Instant.parse("2026-12-14T01:00:00Z"), Instant.parse("2026-12-14T14:30:00Z"), TYPES);

        assertThat(result.type().code()).isEqualTo("DAY");
        assertThat(result.workedMinutes()).isEqualTo(12 * 60 + 30);
        assertThat(result.overtimeMinutes()).isEqualTo(90);
    }

    @Test
    void RPT03_shortShiftHasNoNegativeOvertime() {
        var result = ShiftHours.of(Instant.parse("2026-12-14T01:00:00Z"), Instant.parse("2026-12-14T04:00:00Z"), TYPES);

        assertThat(result.workedMinutes()).isEqualTo(120);
        assertThat(result.overtimeMinutes()).isZero();
    }

    @Test
    void RPT03_autoClosedShiftStillHasClosingTime() {
        // ca tự đóng (BR-27) có ended_at nên vẫn tính giờ như ca đóng tay
        var result = ShiftHours.of(Instant.parse("2026-12-14T01:00:00Z"), Instant.parse("2026-12-14T11:00:00Z"), TYPES);

        assertThat(result.workedMinutes()).isNotNull().isEqualTo(9 * 60);
    }

    @Test
    void RPT03_openShiftHasNoWorkedMinutes() {
        var result = ShiftHours.of(Instant.parse("2026-12-14T01:00:00Z"), null, TYPES);

        assertThat(result.workedMinutes()).isNull();
        assertThat(result.overtimeMinutes()).isNull();
    }

    @Test
    void RPT03_shiftMatchingNoTypeGoesToNearestOpeningTime() {
        // mở 13:00 giờ VN: cách DAY 5 giờ, cách NIGHT 4 giờ → NIGHT
        assertThat(ShiftHours.classify(Instant.parse("2026-12-14T06:00:00Z"), TYPES))
                .isEqualTo(NIGHT);
        // mở 04:00 giờ VN: cách DAY 4 giờ, cách NIGHT 11 giờ → DAY
        assertThat(ShiftHours.classify(Instant.parse("2026-12-13T21:00:00Z"), TYPES))
                .isEqualTo(DAY);
    }

    @Test
    void RPT03_nearestOpeningTimeWrapsAroundMidnight() {
        // mở 00:30 giờ VN: cách NIGHT 7,5 giờ (qua nửa đêm), cách DAY 7,5 giờ → ưu tiên kiểu khai báo trước (DAY)
        assertThat(ShiftHours.classify(Instant.parse("2026-12-13T17:30:00Z"), List.of(NIGHT)))
                .isEqualTo(NIGHT);
    }
}
