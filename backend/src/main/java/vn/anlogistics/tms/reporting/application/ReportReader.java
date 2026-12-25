package vn.anlogistics.tms.reporting.application;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.reporting.domain.GroupBy;
import vn.anlogistics.tms.reporting.domain.Ratio;
import vn.anlogistics.tms.reporting.domain.ReportPeriod;
import vn.anlogistics.tms.reporting.infrastructure.ReportQueries;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.settings.SettingsApi;

/** Ghép số liệu từ các view; ba use case của báo cáo dùng chung, mỗi use case tự kiểm quyền và mở giao dịch. */
@Component
class ReportReader {

    private final ReportQueries queries;
    private final SettingsApi settings;

    ReportReader(ReportQueries queries, SettingsApi settings) {
        this.queries = queries;
        this.settings = settings;
    }

    ReportViews.OperationsReport operations(UUID companyId, ReportPeriod period, GroupBy groupBy) {
        var trips = byKey(queries.trips(companyId, period, groupBy), ReportQueries.TripRow::key);
        var evidence = byKey(queries.evidence(companyId, period, groupBy), ReportQueries.CountRow::key);
        var onTime =
                byKey(queries.onTime(companyId, period, groupBy, tolerance(companyId)), ReportQueries.CountRow::key);
        boolean usage = groupBy == GroupBy.DAY || groupBy == GroupBy.VEHICLE;
        Map<String, ReportQueries.DayCountRow> vehicleDays = usage
                ? byKey(queries.vehicleDays(companyId, period, groupBy), ReportQueries.DayCountRow::key)
                : Map.of();

        var labels = new HashMap<String, String>();
        trips.values().forEach(r -> labels.put(r.key(), r.label()));
        evidence.values().forEach(r -> labels.putIfAbsent(r.key(), r.label()));
        onTime.values().forEach(r -> labels.putIfAbsent(r.key(), r.label()));
        // ngày, xe đang chạy chuyến nhiều ngày có thể chưa có chuyến nào hoàn thành trong kỳ
        vehicleDays.values().forEach(r -> labels.putIfAbsent(r.key(), r.label()));

        List<ReportViews.OperationsRow> rows = labels.entrySet().stream()
                .sorted(Map.Entry.<String, String>comparingByValue().thenComparing(Map.Entry::getKey))
                .map(e -> row(
                        e.getKey(),
                        e.getValue(),
                        trips.get(e.getKey()),
                        evidence.get(e.getKey()),
                        onTime.get(e.getKey()),
                        groupBy,
                        usage ? days(vehicleDays.get(e.getKey())) : null))
                .toList();
        return new ReportViews.OperationsReport(period.from(), period.to(), groupBy, rows);
    }

    ReportViews.KpiReport kpis(UUID companyId, ReportPeriod period) {
        var all = queries.trips(companyId, period, null).getFirst();
        var evidence = queries.evidence(companyId, period, null).getFirst();
        var onTime =
                queries.onTime(companyId, period, null, tolerance(companyId)).getFirst();
        var orders = queries.orders(companyId, period);
        var reliability = queries.reliability(companyId, period);
        long usedDays = queries.vehicleDays(companyId, period, null).stream()
                .mapToLong(ReportQueries.DayCountRow::days)
                .sum();

        return new ReportViews.KpiReport(
                period.from(),
                period.to(),
                all.trips(),
                kpi(
                        Ratio.of(evidence.matched(), evidence.total()),
                        settings.get(companyId, SettingKey.KPI_TARGET_EVIDENCE_PCT)),
                kpi(Ratio.of(all.kmValid(), all.trips()), settings.get(companyId, SettingKey.KPI_TARGET_KM_VALID_PCT)),
                kpi(
                        Ratio.of(all.backfilled(), all.ownTrips()),
                        settings.get(companyId, SettingKey.KPI_TARGET_BACKFILL_MAX_PCT)),
                kpi(Ratio.of(onTime.matched(), onTime.total()), null),
                kpi(Ratio.of(orders.firstAttempt(), orders.ended()), null),
                orders.customerRescheduled(),
                kpi(Ratio.of(orders.paperworkOnTime(), orders.paperworkRequired()), null),
                kpi(Ratio.of(all.withException(), all.trips()), null),
                kpi(Ratio.of(usedDays, queries.fleetSize(companyId) * period.days()), null),
                kpi(Ratio.of(zeroIfNull(all.emptyKm()), zeroIfNull(all.totalKmWithEmpty())), null),
                kpi(
                        Ratio.of(reliability.positionMinutes(), reliability.runningMinutes()),
                        settings.get(companyId, SettingKey.KPI_TARGET_DEVICE_POSITION_PCT)),
                kpi(Ratio.of(reliability.syncedEvents(), reliability.events()), null),
                queries.dispatchMedian(companyId, period),
                queries.durations(companyId, period).stream()
                        .map(d -> new ReportViews.DurationStats(
                                d.customerName(),
                                d.locationName(),
                                d.stops(),
                                d.waitMedian(),
                                d.waitP90(),
                                d.handlingMedian(),
                                d.handlingP90()))
                        .toList(),
                queries.exceptions(companyId, period).stream()
                        .map(x -> new ReportViews.ExceptionCount(x.type(), x.reasonCode(), x.trips()))
                        .toList());
    }

    private ReportViews.OperationsRow row(
            String key,
            String label,
            ReportQueries.@Nullable TripRow trip,
            ReportQueries.@Nullable CountRow evidence,
            ReportQueries.@Nullable CountRow onTime,
            GroupBy groupBy,
            @Nullable Long vehicleUsedDays) {
        long completed = trip == null ? 0 : trip.trips();
        // km của một chuyến chở nhiều khách không chia được theo khách
        boolean km = trip != null && groupBy != GroupBy.CUSTOMER;
        return new ReportViews.OperationsRow(
                key,
                label,
                completed,
                Ratio.of(trip == null ? 0 : trip.kmValid(), completed),
                Ratio.of(trip == null ? 0 : trip.backfilled(), trip == null ? 0 : trip.ownTrips()),
                ratio(evidence),
                ratio(onTime),
                Ratio.of(trip == null ? 0 : trip.withException(), completed),
                km ? trip.totalKm() : null,
                km ? trip.emptyKm() : null,
                vehicleUsedDays);
    }

    private static long days(ReportQueries.@Nullable DayCountRow row) {
        return row == null ? 0 : row.days();
    }

    private int tolerance(UUID companyId) {
        return settings.get(companyId, SettingKey.KPI_ON_TIME_TOLERANCE_MIN);
    }

    private static Ratio ratio(ReportQueries.@Nullable CountRow row) {
        return row == null ? Ratio.of(0L, 0L) : Ratio.of(row.matched(), row.total());
    }

    private static ReportViews.Kpi kpi(Ratio value, @Nullable Integer target) {
        return new ReportViews.Kpi(value, target);
    }

    private static BigDecimal zeroIfNull(@Nullable BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static <T> Map<String, T> byKey(List<T> rows, Function<T, String> key) {
        return rows.stream().collect(Collectors.toMap(key, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }
}
