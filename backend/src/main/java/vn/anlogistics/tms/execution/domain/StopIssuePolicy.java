package vn.anlogistics.tms.execution.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Quy tắc ngoại lệ tại điểm (DRV-06, BR-13, Đ-12). Hàm thuần. */
public final class StopIssuePolicy {

    // cùng danh sách với frontend/packages/domain/src/stop-issue-rules.json (TC-117-U1)
    static final Set<String> PICKUP_TYPES = Set.of("NOT_READY", "SHORT", "OVER", "WRONG_GOODS");
    static final Set<String> DELIVERY_TYPES = Set.of("SHORT", "OVER", "DAMAGED", "PARTIAL_REJECT");
    static final Set<String> FAILURE_PARTIES = Set.of("COMPANY", "CUSTOMER", "OTHER");
    private static final BigDecimal MAX_QTY = new BigDecimal("999999999.999");
    private static final int MAX_ITEMS = 100;

    private StopIssuePolicy() {}

    public record Item(@Nullable UUID orderItemId, BigDecimal expectedQty, BigDecimal actualQty) {}

    /** @param taskType {@code PICKUP} hoặc {@code DELIVERY} */
    public static boolean isValidIssueType(String issueType, String taskType) {
        return switch (taskType) {
            case "PICKUP" -> PICKUP_TYPES.contains(issueType);
            case "DELIVERY" -> DELIVERY_TYPES.contains(issueType);
            default -> false;
        };
    }

    /** Đ-63 (DEC-08): hàng chưa sẵn sàng nghĩa là không có gì lên xe, nên việc lấy là thất bại. */
    public static boolean isFailedPickup(String issueType) {
        return issueType.equals("NOT_READY");
    }

    public static boolean isKnownIssueType(String issueType) {
        return PICKUP_TYPES.contains(issueType) || DELIVERY_TYPES.contains(issueType);
    }

    public static boolean isValidFailureParty(String failureParty) {
        return FAILURE_PARTIES.contains(failureParty);
    }

    /** Số lượng theo dòng hàng là tuỳ chọn; rỗng khi dữ liệu gửi lên sai dạng. */
    public static Optional<List<Item>> parseItems(@Nullable Object raw) {
        if (raw == null) {
            return Optional.of(List.of());
        }
        if (!(raw instanceof List<?> list) || list.size() > MAX_ITEMS) {
            return Optional.empty();
        }
        List<Item> items = new ArrayList<>(list.size());
        for (Object element : list) {
            if (!(element instanceof Map<?, ?> map)) {
                return Optional.empty();
            }
            BigDecimal actual = quantity(map.get("actualQty"));
            BigDecimal expected = quantity(map.get("expectedQty"));
            if (actual == null || expected == null) {
                return Optional.empty();
            }
            UUID orderItemId = null;
            Object rawId = map.get("orderItemId");
            if (rawId != null) {
                try {
                    orderItemId = UUID.fromString(rawId.toString());
                } catch (IllegalArgumentException ex) {
                    return Optional.empty();
                }
            }
            items.add(new Item(orderItemId, expected, actual));
        }
        return Optional.of(List.copyOf(items));
    }

    private static @Nullable BigDecimal quantity(@Nullable Object raw) {
        if (!(raw instanceof Number || raw instanceof String)) {
            return null;
        }
        try {
            var value = new BigDecimal(raw.toString().trim());
            boolean valid = value.signum() >= 0
                    && value.compareTo(MAX_QTY) <= 0
                    && value.stripTrailingZeros().scale() <= 3;
            return valid ? value : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
