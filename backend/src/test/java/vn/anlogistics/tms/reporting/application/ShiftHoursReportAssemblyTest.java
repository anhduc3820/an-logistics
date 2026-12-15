package vn.anlogistics.tms.reporting.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.reporting.domain.ReportPeriod;
import vn.anlogistics.tms.reporting.infrastructure.ReportQueries.ShiftRow;
import vn.anlogistics.tms.settings.SettingKey;

class ShiftHoursReportAssemblyTest {

    private static final ReportPeriod PERIOD =
            new ReportPeriod(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"));
    private static final List<vn.anlogistics.tms.reporting.domain.ShiftHours.ShiftType> TYPES =
            ShiftHoursReportUseCase.shiftTypes(SettingKey.SHIFT_TYPES.defaultValue());

    private final UUID anh = UUID.randomUUID();
    private final UUID binh = UUID.randomUUID();

    private ShiftRow row(UUID driver, String name, String start, String end, String day) {
        return new ShiftRow(
                UUID.randomUUID(),
                driver,
                name,
                Instant.parse(start),
                end == null ? null : Instant.parse(end),
                end == null ? null : "DRIVER",
                LocalDate.parse(day));
    }

    @Test
    void RPT03_defaultSettingParsesToDayAndNightTypes() {
        assertThat(TYPES).extracting(t -> t.code()).containsExactly("DAY", "NIGHT");
        assertThat(TYPES.get(1).standardMinutes()).isEqualTo(480);
    }

    @Test
    void RPT03_totalsPerDriverCountOpenShiftsApart() {
        var report = ShiftHoursReportUseCase.assemble(
                PERIOD,
                List.of(
                        row(anh, "An", "2026-12-14T10:05:00Z", "2026-12-14T19:05:00Z", "2026-12-14"),
                        row(anh, "An", "2026-12-15T01:00:00Z", "2026-12-15T14:30:00Z", "2026-12-15"),
                        row(anh, "An", "2026-12-16T01:00:00Z", null, "2026-12-16"),
                        row(binh, "Bình", "2026-12-14T01:00:00Z", "2026-12-14T11:00:00Z", "2026-12-14")),
                TYPES);

        assertThat(report.drivers()).hasSize(2);
        var an = report.drivers().getFirst();
        assertThat(an.shifts()).isEqualTo(3);
        assertThat(an.openShifts()).isEqualTo(1);
        assertThat(an.workedMinutes()).isEqualTo(8 * 60 + 12 * 60 + 30);
        assertThat(an.overtimeMinutes()).isEqualTo(90);
        assertThat(an.lines()).extracting(l -> l.shiftType()).containsExactly("NIGHT", "DAY", "DAY");
        assertThat(report.drivers().get(1).workedMinutes()).isEqualTo(9 * 60);
    }

    @Test
    void RPT03_noShiftsGivesEmptyReport() {
        assertThat(ShiftHoursReportUseCase.assemble(PERIOD, List.of(), TYPES).drivers())
                .isEmpty();
        assertThat(Map.of()).isEmpty();
    }
}
