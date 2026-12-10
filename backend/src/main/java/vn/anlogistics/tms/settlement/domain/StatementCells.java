package vn.anlogistics.tms.settlement.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.settlement.domain.StatementTemplate.Cell;

/** Phần dùng chung của các mẫu bảng kê: ô trống khi thiếu dữ liệu, nhãn tiếng Việt, ghi chú dữ liệu. */
final class StatementCells {

    private StatementCells() {}

    static Cell text(@Nullable String value) {
        return value == null ? Cell.EMPTY : new Cell.Text(value);
    }

    static Cell count(@Nullable Integer value) {
        return value == null ? Cell.EMPTY : new Cell.Count(value);
    }

    static Cell amount(@Nullable BigDecimal value) {
        return value == null ? Cell.EMPTY : new Cell.Amount(value);
    }

    static Cell time(@Nullable Instant value) {
        return value == null ? Cell.EMPTY : new Cell.Time(value);
    }

    static Cell joined(Collection<? extends @Nullable String> values) {
        return new Cell.Text(values.stream().filter(Objects::nonNull).distinct().collect(Collectors.joining("; ")));
    }

    static String orderType(String code) {
        return switch (code) {
            case "DELIVERY" -> "Giao hàng";
            case "RETURN" -> "Trả hàng";
            case "TRANSFER" -> "Chuyển kho";
            default -> code;
        };
    }

    static String result(String code) {
        return switch (code) {
            case "DONE" -> "Hoàn thành";
            case "DONE_WITH_ISSUES" -> "Hoàn thành có ngoại lệ";
            case "PARTIALLY_DONE" -> "Hoàn thành một phần";
            case "FAILED" -> "Thất bại";
            case "CANCELLED" -> "Đã huỷ";
            default -> code;
        };
    }

    static String pointType(String code) {
        return switch (code) {
            case "PICKUP" -> "Lấy hàng";
            case "DELIVERY" -> "Giao hàng";
            default -> code;
        };
    }

    static String handledBy(@Nullable String code) {
        if (code == null) {
            return "";
        }
        return switch (code) {
            case "DRIVER" -> "Tài xế";
            case "WAREHOUSE" -> "Kho";
            case "HIRED" -> "Thuê ngoài";
            default -> code;
        };
    }

    /** Cột "Ghi chú dữ liệu": số liệu đã sửa, nhập bù, vào kỳ muộn, thiếu quãng đường (BR-18, BR-22, BR-23). */
    static Cell notes(List<String> flags, List<String> factFlags) {
        var notes = new ArrayList<String>();
        if (flags.contains(LineFlags.EDITED)) {
            notes.add("Có số liệu đã sửa");
        }
        if (flags.contains(LineFlags.BACKFILLED)) {
            notes.add("Nhập bù");
        }
        if (flags.contains(LineFlags.LATE_ENTRY)) {
            notes.add("Vào kỳ muộn");
        }
        if (factFlags.contains("distance_unavailable")) {
            notes.add("Thiếu quãng đường thiết bị");
        }
        return new Cell.Text(String.join("; ", notes));
    }
}
