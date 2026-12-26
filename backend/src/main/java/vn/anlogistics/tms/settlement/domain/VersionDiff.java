package vn.anlogistics.tms.settlement.domain;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/** So sánh hai phiên bản bảng kê đã chốt theo từng {@code orderId} (RPT-02, ADR-13). */
public final class VersionDiff {

    public enum ChangeKind {
        ADDED,
        REMOVED,
        CHANGED
    }

    /** Hai giá trị cùng trống nghĩa là trường có đổi nhưng không ghi giá trị. */
    public record FieldChange(
            String field, @Nullable String before, @Nullable String after) {}

    public record OrderDiff(
            UUID orderId,
            String orderCode,
            ChangeKind kind,
            @Nullable StatementVersionLine before,
            @Nullable StatementVersionLine after,
            List<FieldChange> changes) {

        public OrderDiff {
            changes = changes == null ? List.of() : List.copyOf(changes);
        }
    }

    public record StatementVersionDiff(
            int fromVersion,
            int toVersion,
            int addedCount,
            int removedCount,
            int changedCount,
            int unchangedCount,
            List<OrderDiff> diffs) {

        public StatementVersionDiff {
            diffs = diffs == null ? List.of() : List.copyOf(diffs);
        }
    }

    /**
     * Khác biệt của một dòng dựng lại so với dòng đã chốt. {@code lineChecksum} băm dòng dựng lại (trừ chứng từ gốc và
     * tên đọc từ danh mục), để hai thay đổi khác nhau vẫn phân biệt được khi {@code changes} chỉ nêu tên trường (Đ-68).
     */
    public record LateChanges(List<FieldChange> changes, String lineChecksum) {

        public LateChanges {
            changes = List.copyOf(changes);
        }
    }

    /** Trường có quy tắc so riêng ở {@link #diffFields}; tên địa điểm nằm trong {@code stops}. */
    private static final Set<String> COMPARED = Set.of(
            "orderStatus",
            "completedAt",
            "lateCancel",
            "cancelReasonCode",
            "returnOrderIds",
            "tripCode",
            "vehiclePlate",
            "vehicleTypeName",
            "trips",
            "pickupPlaces",
            "deliveryPlaces",
            "stopCount",
            "totalKm",
            "loadedKm",
            "emptyKm",
            "overnightCount",
            "weightKg",
            "volumeM3",
            "packages",
            "pallets",
            "redeliveryCustomer",
            "redeliveryCompany",
            "factFlags",
            "customerRef",
            "paperworkStatus",
            "paperworkReceivedAt",
            "stops");

    private VersionDiff() {}

    public static StatementVersionDiff compare(
            int fromVersion, List<StatementVersionLine> linesA, int toVersion, List<StatementVersionLine> linesB) {
        Map<UUID, StatementVersionLine> mapA = new LinkedHashMap<>();
        linesA.forEach(l -> mapA.put(l.orderId(), l));
        Map<UUID, StatementVersionLine> mapB = new LinkedHashMap<>();
        linesB.forEach(l -> mapB.put(l.orderId(), l));

        var allOrderIds = new LinkedHashSet<UUID>();
        allOrderIds.addAll(mapA.keySet());
        allOrderIds.addAll(mapB.keySet());

        int added = 0;
        int removed = 0;
        int changed = 0;
        int unchanged = 0;
        var diffs = new ArrayList<OrderDiff>();

        for (UUID orderId : allOrderIds) {
            var a = mapA.get(orderId);
            var b = mapB.get(orderId);
            if (a == null && b != null) {
                added++;
                diffs.add(new OrderDiff(orderId, b.data().orderCode(), ChangeKind.ADDED, null, b, List.of()));
            } else if (a != null && b == null) {
                removed++;
                diffs.add(new OrderDiff(orderId, a.data().orderCode(), ChangeKind.REMOVED, a, null, List.of()));
            } else if (a != null) {
                var fieldChanges = diffFields(a, b);
                if (fieldChanges.isEmpty()) {
                    unchanged++;
                } else {
                    changed++;
                    diffs.add(new OrderDiff(orderId, b.data().orderCode(), ChangeKind.CHANGED, a, b, fieldChanges));
                }
            }
        }

        return new StatementVersionDiff(fromVersion, toVersion, added, removed, changed, unchanged, diffs);
    }

    /**
     * Khác biệt của dòng dựng lại so với dòng đã chốt (BR-24, Đ-68). Không tính trạng thái chứng từ gốc và tên đọc lại từ
     * danh mục. Trường chưa có quy tắc so vẫn được nêu tên; tên người nhận không bao giờ được ghi ra.
     */
    public static LateChanges lateChanges(StatementVersionLine closed, StatementVersionLine rebuilt) {
        var before = closed.data();
        var after = withNamesOf(before, rebuilt.data());
        var changes = new ArrayList<FieldChange>();

        var sameRecipients = after.stops().stream()
                .map(s -> stopIn(before, s.orderPointId())
                        .map(old -> withNames(s, s.placeName(), old.recipientName()))
                        .orElse(s))
                .toList();
        if (!sameRecipients.equals(after.stops())) {
            changes.add(new FieldChange("recipientName", null, null));
        }
        var comparable = with(after, after.vehicleTypeName(), after.trips(), sameRecipients, before);
        changes.addAll(diffFields(
                closed, new StatementVersionLine(rebuilt.orderId(), rebuilt.tripId(), rebuilt.flags(), comparable)));

        for (RecordComponent field : StatementLineData.class.getRecordComponents()) {
            if (!COMPARED.contains(field.getName())
                    && !Objects.equals(valueOf(field, before), valueOf(field, comparable))) {
                changes.add(new FieldChange(field.getName(), null, null));
            }
        }
        return new LateChanges(
                changes,
                Checksum.sha256(new StatementVersionLine(
                        rebuilt.orderId(),
                        rebuilt.tripId(),
                        rebuilt.flags().stream().sorted().toList(),
                        withoutNames(after, before))));
    }

    /**
     * Bỏ tên địa điểm và loại xe trước khi băm: điểm và chuyến đến sau khi chốt cũng đọc lại tên từ danh mục, mà ID của
     * chúng đã có trong dòng.
     */
    private static StatementLineData withoutNames(StatementLineData line, StatementLineData closed) {
        var trips = line.trips().stream()
                .map(t -> withVehicleType(t, null, t.orderCount()))
                .toList();
        var stops = line.stops().stream()
                .map(s -> withNames(s, "", s.recipientName()))
                .toList();
        return with(line, null, trips, stops, closed);
    }

    private static StatementLineData.TripSummary withVehicleType(
            StatementLineData.TripSummary t, @Nullable String vehicleTypeName, @Nullable Integer orderCount) {
        return new StatementLineData.TripSummary(
                t.tripId(), t.tripCode(), t.kind(), t.vehiclePlate(), vehicleTypeName, t.completedAt(), orderCount);
    }

    /** Lấy lại tên địa điểm (cùng điểm của đơn) và tên loại xe (cùng chuyến) của dòng đã chốt. */
    private static StatementLineData withNamesOf(StatementLineData closed, StatementLineData rebuilt) {
        String vehicleTypeName = Objects.equals(closed.tripId(), rebuilt.tripId())
                ? closed.vehicleTypeName()
                : rebuilt.vehicleTypeName();
        var trips = rebuilt.trips().stream()
                .map(t -> closed.trips().stream()
                        .filter(old -> old.tripId().equals(t.tripId()))
                        .findFirst()
                        .map(old -> withVehicleType(
                                t, old.vehicleTypeName(), old.orderCount() == null ? null : t.orderCount()))
                        .orElse(t))
                .toList();
        var stops = rebuilt.stops().stream()
                .map(s -> stopIn(closed, s.orderPointId())
                        .map(old -> withNames(s, old.placeName(), s.recipientName()))
                        .orElse(s))
                .toList();
        return with(rebuilt, vehicleTypeName, trips, stops, closed);
    }

    private static Optional<StatementLineData.StopDetail> stopIn(StatementLineData line, UUID orderPointId) {
        return line.stops().stream()
                .filter(s -> s.orderPointId().equals(orderPointId))
                .findFirst();
    }

    private static StatementLineData.StopDetail withNames(
            StatementLineData.StopDetail s, String placeName, @Nullable String recipientName) {
        return new StatementLineData.StopDetail(
                s.orderPointId(),
                s.stopId(),
                s.tripId(),
                s.tripCode(),
                s.vehiclePlate(),
                s.pointType(),
                s.seq(),
                s.attemptNo(),
                placeName,
                s.arrivedAt(),
                s.workStartedAt(),
                s.completedAt(),
                s.departedAt(),
                s.waitMin(),
                s.handlingMin(),
                s.handledBy(),
                recipientName,
                s.result(),
                s.backfilled(),
                s.proofs(),
                s.palletsDelivered(),
                s.palletsReturned());
    }

    /** Danh sách không có thứ tự được sắp lại; chứng từ và nơi lấy, giao (theo tên điểm dừng) lấy của dòng đã chốt. */
    private static StatementLineData with(
            StatementLineData d,
            @Nullable String vehicleTypeName,
            List<StatementLineData.TripSummary> trips,
            List<StatementLineData.StopDetail> stops,
            StatementLineData closed) {
        return new StatementLineData(
                d.orderId(),
                d.orderCode(),
                d.customerRef(),
                d.orderType(),
                d.orderStatus(),
                d.completedAt(),
                d.lateCancel(),
                d.cancelReasonCode(),
                d.parentOrderId(),
                d.returnOfOrderId(),
                d.returnOrderIds().stream().sorted().toList(),
                d.tripId(),
                d.tripCode(),
                d.tripKind(),
                d.outsourced(),
                d.vehiclePlate(),
                vehicleTypeName,
                trips,
                closed.pickupPlaces(),
                closed.deliveryPlaces(),
                d.stopCount(),
                d.totalKm(),
                d.loadedKm(),
                d.emptyKm(),
                d.overnightCount(),
                d.weightKg(),
                d.volumeM3(),
                d.packages(),
                d.pallets(),
                d.redeliveryCustomer(),
                d.redeliveryCompany(),
                d.factFlags().stream().sorted().toList(),
                closed.paperworkStatus(),
                closed.paperworkReceivedAt(),
                stops);
    }

    private static @Nullable Object valueOf(RecordComponent field, StatementLineData line) {
        try {
            return field.getAccessor().invoke(line);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Không đọc được trường " + field.getName(), e);
        }
    }

    private static List<FieldChange> diffFields(StatementVersionLine a, StatementVersionLine b) {
        var changes = new ArrayList<FieldChange>();
        var da = a.data();
        var db = b.data();

        checkStr(changes, "orderStatus", da.orderStatus(), db.orderStatus());
        checkStr(
                changes,
                "completedAt",
                Objects.toString(da.completedAt(), null),
                Objects.toString(db.completedAt(), null));
        checkStr(changes, "cancelReasonCode", da.cancelReasonCode(), db.cancelReasonCode());
        checkStr(changes, "tripCode", da.tripCode(), db.tripCode());
        checkStr(changes, "vehiclePlate", da.vehiclePlate(), db.vehiclePlate());
        checkStr(changes, "vehicleTypeName", da.vehicleTypeName(), db.vehicleTypeName());
        checkDec(changes, "totalKm", da.totalKm(), db.totalKm());
        checkDec(changes, "loadedKm", da.loadedKm(), db.loadedKm());
        checkDec(changes, "emptyKm", da.emptyKm(), db.emptyKm());
        checkInt(changes, "stopCount", da.stopCount(), db.stopCount());
        checkInt(changes, "overnightCount", da.overnightCount(), db.overnightCount());
        checkDec(changes, "weightKg", da.weightKg(), db.weightKg());
        checkDec(changes, "volumeM3", da.volumeM3(), db.volumeM3());
        checkInt(changes, "packages", da.packages(), db.packages());
        checkInt(changes, "pallets", da.pallets(), db.pallets());
        checkInt(changes, "redeliveryCustomer", da.redeliveryCustomer(), db.redeliveryCustomer());
        checkInt(changes, "redeliveryCompany", da.redeliveryCompany(), db.redeliveryCompany());
        checkStr(changes, "lateCancel", Boolean.toString(da.lateCancel()), Boolean.toString(db.lateCancel()));
        checkStr(changes, "paperworkStatus", da.paperworkStatus(), db.paperworkStatus());
        checkStr(changes, "customerRef", da.customerRef(), db.customerRef());
        checkStr(
                changes,
                "paperworkReceivedAt",
                Objects.toString(da.paperworkReceivedAt(), null),
                Objects.toString(db.paperworkReceivedAt(), null));

        checkStr(changes, "flags", sorted(a.flags()), sorted(b.flags()));

        checkStr(changes, "factFlags", sorted(da.factFlags()), sorted(db.factFlags()));
        checkList(
                changes,
                "returnOrderIds",
                da.returnOrderIds().stream().sorted().toList(),
                db.returnOrderIds().stream().sorted().toList(),
                ids -> ids.size() + " đơn");
        checkList(changes, "trips", da.trips(), withKnownOrderCounts(da, db), VersionDiff::tripCodes);
        checkList(
                changes,
                "stops",
                da.stops(),
                db.stops(),
                stops -> stops.size() + " điểm (" + summarizeStops(stops) + ")");
        return changes;
    }

    /** Phiên bản chốt trước khi có số đơn trên chuyến: trường trống tính là không đổi (EP-015-V04). */
    private static List<StatementLineData.TripSummary> withKnownOrderCounts(
            StatementLineData before, StatementLineData after) {
        return after.trips().stream()
                .map(t -> before.trips().stream()
                                .anyMatch(old -> old.tripId().equals(t.tripId()) && old.orderCount() == null)
                        ? withVehicleType(t, t.vehicleTypeName(), null)
                        : t)
                .toList();
    }

    private static String sorted(List<String> values) {
        return values.stream().sorted().collect(Collectors.joining(","));
    }

    private static String tripCodes(List<StatementLineData.TripSummary> trips) {
        return trips.stream().map(StatementLineData.TripSummary::tripCode).collect(Collectors.joining(", "));
    }

    private static String summarizeStops(List<StatementLineData.StopDetail> stops) {
        return stops.stream()
                .map(s -> s.placeName()
                        + ":arrived=" + s.arrivedAt()
                        + ",workStarted=" + s.workStartedAt()
                        + ",done=" + s.completedAt()
                        + ",departed=" + s.departedAt()
                        + ",wait=" + s.waitMin()
                        + ",handle=" + s.handlingMin()
                        + ",by=" + s.handledBy()
                        + ",trip=" + s.tripCode()
                        + ",result=" + s.result()
                        + ",palletsOut=" + s.palletsDelivered()
                        + ",palletsBack=" + s.palletsReturned()
                        + ",proofs=" + s.proofs().size())
                .collect(Collectors.joining("; "));
    }

    private static void checkStr(List<FieldChange> out, String field, @Nullable String before, @Nullable String after) {
        if (!Objects.equals(before, after)) {
            out.add(new FieldChange(field, before, after));
        }
    }

    /** Hai danh sách khác nhau mà phần mô tả giống nhau thì chỉ nêu tên trường. */
    private static <T> void checkList(
            List<FieldChange> out, String field, List<T> before, List<T> after, Function<List<T>, String> describe) {
        if (!before.equals(after)) {
            String a = describe.apply(before);
            String b = describe.apply(after);
            out.add(a.equals(b) ? new FieldChange(field, null, null) : new FieldChange(field, a, b));
        }
    }

    private static void checkInt(
            List<FieldChange> out, String field, @Nullable Integer before, @Nullable Integer after) {
        if (!Objects.equals(before, after)) {
            out.add(new FieldChange(
                    field, before == null ? null : before.toString(), after == null ? null : after.toString()));
        }
    }

    private static void checkDec(
            List<FieldChange> out, String field, @Nullable BigDecimal before, @Nullable BigDecimal after) {
        boolean same =
                (before == null && after == null) || (before != null && after != null && before.compareTo(after) == 0);
        if (!same) {
            out.add(new FieldChange(
                    field,
                    before == null ? null : before.stripTrailingZeros().toPlainString(),
                    after == null ? null : after.stripTrailingZeros().toPlainString()));
        }
    }
}
