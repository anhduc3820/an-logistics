package vn.anlogistics.tms.dispatch.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTrip;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTripOrder;
import vn.anlogistics.tms.shared.BusinessTime;

/**
 * Nội dung giấy vận tải (Đ-18), cùng quy tắc với {@code buildWaybill} trên app tài xế. Danh sách trường, thứ tự và
 * nhãn phải trùng {@code frontend/packages/domain/src/waybill-fields.json} ({@code WaybillDocumentTest} so khớp).
 */
record WaybillDocument(int version, List<Row> rows, List<String> route, List<Order> orders) {

    record Row(String key, String label, String value) {}

    record Order(String code, List<Row> rows) {}

    private record Field<T>(String key, String label, Function<T, @Nullable String> read) {}

    private static final Set<String> GONE = Set.of("CANCELLED", "TRANSFERRED", "SKIPPED");
    private static final String MISSING = "—";
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(BusinessTime.BUSINESS_ZONE);

    private static final List<Field<DriverTrip>> TRIP_FIELDS = List.of(
            new Field<>("tripCode", "Mã chuyến", DriverTrip::code),
            new Field<>(
                    "operatorName",
                    "Đơn vị kinh doanh vận tải",
                    t -> t.operator().name()),
            new Field<>(
                    "transportLicenseNo",
                    "Số giấy phép kinh doanh vận tải",
                    t -> t.operator().transportLicenseNo()),
            new Field<>("operatorAddress", "Địa chỉ đơn vị", t -> t.operator().addressText()),
            new Field<>("operatorPhone", "Điện thoại đơn vị", t -> t.operator().phone()),
            new Field<>("vehiclePlate", "Biển số xe", DriverTrip::vehiclePlate),
            new Field<>("trailerPlate", "Biển số rơ-moóc", DriverTrip::trailerPlate),
            new Field<>("driverName", "Họ tên lái xe", DriverTrip::driverName),
            new Field<>("plannedStartAt", "Thời gian đi dự kiến", t -> time(t.plannedStartAt())),
            new Field<>("plannedEndAt", "Thời gian đến dự kiến", t -> time(t.plannedEndAt())));

    private static final List<Field<DriverTripOrder>> ORDER_FIELDS = List.of(
            new Field<>("customerName", "Người thuê vận tải", DriverTripOrder::customerName),
            new Field<>("contractCode", "Số hợp đồng", DriverTripOrder::contractCode),
            new Field<>("cargoDescription", "Loại hàng", DriverTripOrder::cargoDescription),
            new Field<>("totalWeightKg", "Khối lượng", o -> measure(o.totalWeightKg(), 2, "kg")),
            new Field<>("totalVolumeM3", "Thể tích", o -> measure(o.totalVolumeM3(), 3, "m³")),
            new Field<>("totalPackages", "Số kiện", o -> {
                Integer packages = o.totalPackages();
                return packages == null ? null : number(BigDecimal.valueOf(packages), 2);
            }));

    static WaybillDocument from(DriverTrip trip) {
        var stops = trip.stops().stream()
                .filter(s -> !GONE.contains(s.status()))
                .sorted(Comparator.comparingInt(s -> s.seq()))
                .toList();
        var carried = stops.stream()
                .flatMap(s -> s.tasks().stream())
                .filter(t -> !GONE.contains(t.status()))
                .map(t -> t.orderId())
                .collect(Collectors.toSet());
        return new WaybillDocument(
                trip.waybillVersion(),
                rows(TRIP_FIELDS, trip),
                stops.stream().map(s -> orMissing(s.addressText())).toList(),
                trip.orders().stream()
                        .filter(o -> carried.contains(o.id()))
                        .map(o -> new Order(o.code(), rows(ORDER_FIELDS, o)))
                        .toList());
    }

    private static <T> List<Row> rows(List<Field<T>> fields, T source) {
        return fields.stream()
                .map(f -> new Row(f.key(), f.label(), orMissing(f.read().apply(source))))
                .toList();
    }

    private static String orMissing(@Nullable String value) {
        return value == null ? MISSING : value;
    }

    private static @Nullable String time(@Nullable Instant at) {
        return at == null ? null : DATE_TIME.format(at);
    }

    private static @Nullable String measure(@Nullable BigDecimal value, int decimals, String unit) {
        return value == null ? null : number(value, decimals) + " " + unit;
    }

    /** Số kiểu Việt Nam (8.450,5), làm tròn giống {@code Intl.NumberFormat} trên app. */
    private static String number(BigDecimal value, int decimals) {
        var format = new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(Locale.of("vi", "VN")));
        format.setMaximumFractionDigits(decimals);
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(value);
    }
}
