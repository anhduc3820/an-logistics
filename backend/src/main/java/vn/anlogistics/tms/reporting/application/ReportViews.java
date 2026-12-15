package vn.anlogistics.tms.reporting.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.reporting.domain.GroupBy;
import vn.anlogistics.tms.reporting.domain.Ratio;

/** Hình dạng trả về của báo cáo vận hành và bảng chỉ số (RPT-03). */
public final class ReportViews {

    private ReportViews() {}

    public record OperationsReport(LocalDate from, LocalDate to, GroupBy groupBy, List<OperationsRow> rows) {}

    /**
     * Chỉ số không chia được theo chiều đang nhóm thì {@code null}: km và số ngày xe theo khách, số ngày xe theo
     * tài xế (Đ-44).
     */
    public record OperationsRow(
            String key,
            String label,
            long completedTrips,
            Ratio kmValid,
            Ratio backfilled,
            Ratio evidenceComplete,
            Ratio onTime,
            Ratio withException,
            @Nullable BigDecimal totalKm,
            @Nullable BigDecimal emptyKm,
            @Nullable Long vehicleUsedDays) {}

    /** @param targetPercent mục tiêu tháng đầu ở tab 2, {@code null} khi tài liệu ghi "lấy mốc" */
    public record Kpi(Ratio value, @Nullable Integer targetPercent) {}

    public record DurationStats(
            String customerName,
            @Nullable String locationName,
            long stops,
            @Nullable BigDecimal waitMedianMin,
            @Nullable BigDecimal waitP90Min,
            @Nullable BigDecimal handlingMedianMin,
            @Nullable BigDecimal handlingP90Min) {}

    public record ExceptionCount(String type, @Nullable String reasonCode, long trips) {}

    public record KpiReport(
            LocalDate from,
            LocalDate to,
            long completedTrips,
            Kpi evidenceComplete,
            Kpi kmValid,
            Kpi backfilled,
            Kpi onTime,
            Kpi firstAttempt,
            long customerRescheduledOrders,
            Kpi paperworkOnTime,
            Kpi withException,
            Kpi vehicleUsage,
            Kpi emptyKm,
            Kpi devicePosition,
            Kpi syncedWithin2Min,
            @Nullable BigDecimal dispatchMedianMin,
            List<DurationStats> durations,
            List<ExceptionCount> exceptions) {}

    /** Giờ ca theo tài xế (RPT-03, Đ-48 điểm 6); số phút, không tính lương. */
    public record ShiftHoursReport(LocalDate from, LocalDate to, List<DriverShiftHours> drivers) {}

    public record DriverShiftHours(
            UUID driverUserId,
            String driverName,
            long shifts,
            long openShifts,
            long workedMinutes,
            long overtimeMinutes,
            List<ShiftLine> lines) {}

    public record ShiftLine(
            UUID shiftId,
            LocalDate businessDate,
            String shiftType,
            Instant startedAt,
            @Nullable Instant endedAt,
            @Nullable String endReason,
            @Nullable Long workedMinutes,
            @Nullable Long overtimeMinutes) {}
}
