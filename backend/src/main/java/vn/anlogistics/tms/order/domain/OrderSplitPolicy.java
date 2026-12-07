package vn.anlogistics.tms.order.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Tách đơn (BR-03): tổng kg, m³, số kiện, pallet của mọi đơn con (đã có + mới) không vượt đơn cha. Dùng
 * {@link BigDecimal}, không dùng số thực.
 */
public final class OrderSplitPolicy {

    private OrderSplitPolicy() {}

    public record Quantities(
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3,
            @Nullable Integer packages,
            @Nullable Integer pallets) {}

    /** Trả danh sách vi phạm; rỗng là hợp lệ. Giá trị {@code null} ở đơn cha nghĩa là không giới hạn chiều đó. */
    public static List<FieldViolation> check(
            Quantities parent, List<Quantities> existingChildren, List<Quantities> newChildren) {
        var all = new ArrayList<Quantities>(existingChildren);
        all.addAll(newChildren);
        var violations = new ArrayList<FieldViolation>();

        if (parent.weightKg() != null) {
            BigDecimal sum = sumDecimal(all.stream().map(Quantities::weightKg).toList());
            if (sum.compareTo(parent.weightKg()) > 0) {
                violations.add(new FieldViolation(
                        "children", "WEIGHT_EXCEEDS_PARENT", "Tổng khối lượng các đơn con vượt đơn cha"));
            }
        }
        if (parent.volumeM3() != null) {
            BigDecimal sum = sumDecimal(all.stream().map(Quantities::volumeM3).toList());
            if (sum.compareTo(parent.volumeM3()) > 0) {
                violations.add(new FieldViolation(
                        "children", "VOLUME_EXCEEDS_PARENT", "Tổng thể tích các đơn con vượt đơn cha"));
            }
        }
        if (parent.packages() != null) {
            long sum = sumInt(all.stream().map(Quantities::packages).toList());
            if (sum > parent.packages()) {
                violations.add(new FieldViolation(
                        "children", "PACKAGES_EXCEEDS_PARENT", "Tổng số kiện các đơn con vượt đơn cha"));
            }
        }
        if (parent.pallets() != null) {
            long sum = sumInt(all.stream().map(Quantities::pallets).toList());
            if (sum > parent.pallets()) {
                violations.add(new FieldViolation(
                        "children", "PALLETS_EXCEEDS_PARENT", "Tổng số pallet các đơn con vượt đơn cha"));
            }
        }
        return List.copyOf(violations);
    }

    private static BigDecimal sumDecimal(List<@Nullable BigDecimal> values) {
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal v : values) {
            if (v != null) {
                sum = sum.add(v);
            }
        }
        return sum;
    }

    private static long sumInt(List<@Nullable Integer> values) {
        long sum = 0;
        for (Integer v : values) {
            if (v != null) {
                sum += v;
            }
        }
        return sum;
    }
}
