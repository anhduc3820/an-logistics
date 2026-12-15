package vn.anlogistics.tms.settlement.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Mẫu bảng kê đã duyệt ở M3 (tab 6 § Xuất file, {@code docs/mau-bang-ke/}). Excel và PDF dựng từ cùng một bảng ô này
 * (ADR-17), nên hai định dạng luôn khớp nhau.
 */
public sealed interface StatementTemplate permits ByOrderTemplate, ByStopTemplate {

    /** Giá trị của {@code contracts.statement_template} và tham số {@code template=}. */
    String code();

    String title();

    List<String> headers();

    /** Tiêu đề của một bảng kê cụ thể: thêm cột vỏ pallet khi có dòng mang số pallet (BR-33, Đ-50). */
    default List<String> headers(List<StatementVersionLine> lines) {
        return headers();
    }

    List<List<Cell>> rows(List<StatementVersionLine> lines);

    static StatementTemplate of(String code) {
        return switch (code) {
            case ByOrderTemplate.CODE -> new ByOrderTemplate();
            case ByStopTemplate.CODE -> new ByStopTemplate();
            default -> throw new IllegalArgumentException("Unknown statement template: " + code);
        };
    }

    static boolean isKnown(String code) {
        return ByOrderTemplate.CODE.equals(code) || ByStopTemplate.CODE.equals(code);
    }

    /** Bảng kê có ít nhất một điểm mang số pallet giao hoặc thu về (khách bật thu hồi vỏ). */
    static boolean hasPallets(List<StatementVersionLine> lines) {
        return lines.stream()
                .flatMap(l -> l.data().stops().stream())
                .anyMatch(s -> s.palletsDelivered() != null || s.palletsReturned() != null);
    }

    /** Ba cột thêm trước "Ghi chú dữ liệu" của mẫu có số pallet. */
    List<String> PALLET_HEADERS = List.of("Pallet giao", "Vỏ pallet thu về", "Chênh lệch vỏ");

    /** Một ô; định dạng số và ngày kiểu Việt Nam do bộ ghi quyết định. */
    sealed interface Cell {

        record Text(String value) implements Cell {}

        record Count(long value) implements Cell {}

        record Amount(BigDecimal value) implements Cell {}

        record Time(Instant value) implements Cell {}

        /** Ảnh bằng chứng của một điểm; bộ ghi đổi mỗi khoá S3 thành một đường dẫn {@code /p/{code}}. */
        record Photos(List<StatementLineData.ProofRef> proofs) implements Cell {
            public Photos {
                proofs = List.copyOf(proofs);
            }
        }

        Cell EMPTY = new Text("");
    }
}
