package vn.anlogistics.tms.settlement.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/** So sánh hai phiên bản bảng kê đã chốt theo từng {@code orderId} (RPT-02, ADR-13). */
public final class VersionDiff {

    public enum ChangeKind {
        ADDED,
        REMOVED,
        CHANGED
    }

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

    private static List<FieldChange> diffFields(StatementVersionLine a, StatementVersionLine b) {
        var changes = new ArrayList<FieldChange>();
        var da = a.data();
        var db = b.data();

        checkStr(changes, "orderStatus", da.orderStatus(), db.orderStatus());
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

        String flagsA = a.flags().stream().sorted().collect(Collectors.joining(","));
        String flagsB = b.flags().stream().sorted().collect(Collectors.joining(","));
        checkStr(changes, "flags", flagsA, flagsB);

        if (!Objects.equals(da.stops(), db.stops())) {
            changes.add(new FieldChange(
                    "stops",
                    da.stops().size() + " điểm (" + summarizeStops(da.stops()) + ")",
                    db.stops().size() + " điểm (" + summarizeStops(db.stops()) + ")"));
        }
        return changes;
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
                        + ",by=" + s.handledBy())
                .collect(Collectors.joining("; "));
    }

    private static void checkStr(List<FieldChange> out, String field, @Nullable String before, @Nullable String after) {
        if (!Objects.equals(before, after)) {
            out.add(new FieldChange(field, before, after));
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
