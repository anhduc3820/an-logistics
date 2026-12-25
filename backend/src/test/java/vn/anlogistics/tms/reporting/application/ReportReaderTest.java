package vn.anlogistics.tms.reporting.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.reporting.domain.ReportPeriod;
import vn.anlogistics.tms.reporting.infrastructure.ReportQueries;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;

class ReportReaderTest {

    /** TC-311-U1: mục tiêu trên báo cáo lấy từ cài đặt của công ty (RPT-03, Đ-73). */
    @Test
    void RPT03_targetsComeFromTheSettings() {
        UUID company = UUID.randomUUID();
        var queries = mock(ReportQueries.class);
        var settings = mock(SettingsApi.class);
        when(queries.trips(any(), any(), any())).thenReturn(List.of(mock(ReportQueries.TripRow.class)));
        when(queries.evidence(any(), any(), any())).thenReturn(List.of(mock(ReportQueries.CountRow.class)));
        when(queries.onTime(any(), any(), any(), anyInt())).thenReturn(List.of(mock(ReportQueries.CountRow.class)));
        when(queries.orders(any(), any())).thenReturn(mock(ReportQueries.OrderCounts.class));
        when(queries.reliability(any(), any())).thenReturn(mock(ReportQueries.Reliability.class));
        when(settings.get(company, SettingKey.KPI_ON_TIME_TOLERANCE_MIN)).thenReturn(15);
        when(settings.get(company, SettingKey.KPI_TARGET_EVIDENCE_PCT)).thenReturn(81);
        when(settings.get(company, SettingKey.KPI_TARGET_KM_VALID_PCT)).thenReturn(82);
        when(settings.get(company, SettingKey.KPI_TARGET_BACKFILL_MAX_PCT)).thenReturn(83);
        when(settings.get(company, SettingKey.KPI_TARGET_DEVICE_POSITION_PCT)).thenReturn(84);

        var report = new ReportReader(queries, settings)
                .kpis(company, new ReportPeriod(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31")));

        assertThat(List.of(report.evidenceComplete(), report.kmValid(), report.backfilled(), report.devicePosition()))
                .extracting(ReportViews.Kpi::targetPercent)
                .containsExactly(81, 82, 83, 84);
    }
}
