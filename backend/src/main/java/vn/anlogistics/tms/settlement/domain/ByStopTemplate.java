package vn.anlogistics.tms.settlement.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import vn.anlogistics.tms.settlement.domain.StatementTemplate.Cell;

/**
 * Mẫu 2: một dòng là một điểm lấy/giao của đơn ({@code docs/mau-bang-ke/bang-ke-mau-2-theo-diem.xlsx}). Đơn không có
 * điểm nào đã chạy (huỷ muộn) vẫn có một dòng, để không biến mất khỏi bảng kê.
 */
public final class ByStopTemplate implements StatementTemplate {

    public static final String CODE = "BY_STOP";

    private static final List<String> HEADERS = List.of(
            "STT",
            "Mã đơn",
            "Mã tham chiếu của khách",
            "Mã chuyến",
            "Biển số",
            "Loại điểm",
            "Địa điểm",
            "Lượt giao",
            "Giờ đến",
            "Giờ bắt đầu bốc/dỡ",
            "Giờ rời đi",
            "Thời gian chờ (phút)",
            "Thời gian bốc/dỡ (phút)",
            "Người bốc xếp",
            "Người nhận thực tế",
            "Kết quả",
            "Ảnh bằng chứng",
            "Ghi chú dữ liệu");

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public String title() {
        return "BẢNG KÊ CHI TIẾT THEO ĐIỂM DỪNG";
    }

    @Override
    public List<String> headers() {
        return HEADERS;
    }

    @Override
    public List<String> headers(List<StatementVersionLine> lines) {
        return StatementCells.withPalletHeaders(HEADERS, StatementTemplate.hasPallets(lines));
    }

    @Override
    public List<List<Cell>> rows(List<StatementVersionLine> lines) {
        boolean pallets = StatementTemplate.hasPallets(lines);
        var rows = new ArrayList<List<Cell>>();
        for (var line : lines) {
            var d = line.data();
            if (d.stops().isEmpty()) {
                var empty = new ArrayList<>(Collections.nCopies(HEADERS.size(), Cell.EMPTY));
                empty.set(0, new Cell.Count(rows.size() + 1L));
                empty.set(1, new Cell.Text(d.orderCode()));
                empty.set(2, StatementCells.text(d.customerRef()));
                empty.set(3, StatementCells.text(d.tripCode()));
                empty.set(4, StatementCells.text(d.vehiclePlate()));
                empty.set(15, new Cell.Text(StatementCells.result(d.orderStatus())));
                empty.set(17, StatementCells.notes(line.flags(), d.factFlags()));
                rows.add(StatementCells.withPalletCells(List.copyOf(empty), pallets, null, null));
                continue;
            }
            for (var s : d.stops()) {
                var flags = new ArrayList<>(line.flags());
                // Cờ nhập bù ở dòng là của cả đơn; ở mẫu theo điểm chỉ ghi vào điểm thật sự nhập bù
                flags.remove(LineFlags.BACKFILLED);
                if (s.backfilled()) {
                    flags.add(LineFlags.BACKFILLED);
                }
                rows.add(StatementCells.withPalletCells(
                        List.of(
                                new Cell.Count(rows.size() + 1L),
                                new Cell.Text(d.orderCode()),
                                StatementCells.text(d.customerRef()),
                                StatementCells.text(s.tripCode()),
                                StatementCells.text(s.vehiclePlate()),
                                new Cell.Text(StatementCells.pointType(s.pointType())),
                                new Cell.Text(s.placeName()),
                                new Cell.Count(s.attemptNo()),
                                StatementCells.time(s.arrivedAt()),
                                StatementCells.time(s.workStartedAt()),
                                StatementCells.time(s.departedAt()),
                                StatementCells.count(s.waitMin()),
                                StatementCells.count(s.handlingMin()),
                                new Cell.Text(StatementCells.handledBy(s.handledBy(), s.result(), d.factFlags())),
                                StatementCells.text(s.recipientName()),
                                new Cell.Text(StatementCells.result(s.result())),
                                new Cell.Photos(s.proofs()),
                                StatementCells.notes(flags, d.factFlags())),
                        pallets,
                        s.palletsDelivered(),
                        s.palletsReturned()));
            }
        }
        return rows;
    }
}
