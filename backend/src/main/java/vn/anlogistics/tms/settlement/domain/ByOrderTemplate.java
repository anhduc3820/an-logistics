package vn.anlogistics.tms.settlement.domain;

import java.util.ArrayList;
import java.util.List;
import vn.anlogistics.tms.settlement.domain.StatementTemplate.Cell;

/** Mẫu 1: một dòng là một đơn hàng ({@code docs/mau-bang-ke/bang-ke-mau-1-theo-don.xlsx}). */
public final class ByOrderTemplate implements StatementTemplate {

    public static final String CODE = "STANDARD";

    private static final List<String> HEADERS = List.of(
            "STT",
            "Ngày hoàn thành",
            "Mã đơn",
            "Mã tham chiếu của khách",
            "Loại đơn",
            "Mã chuyến",
            "Biển số",
            "Loại xe thực dùng",
            "Nơi lấy",
            "Nơi giao",
            "Số điểm dừng",
            "Km chuyến (chung)",
            "Số đơn trên chuyến",
            "Km có hàng",
            "Km rỗng",
            "Số đêm",
            "Khối lượng (kg)",
            "Thể tích (m³)",
            "Số kiện",
            "Số pallet",
            "Giao lại do khách",
            "Giao lại do công ty",
            "Huỷ muộn",
            "Đơn hàng hoàn",
            "Kết quả",
            "Ghi chú dữ liệu");

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public String title() {
        return "BẢNG KÊ VẬN CHUYỂN THEO ĐƠN HÀNG";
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
        var rows = new ArrayList<List<Cell>>(lines.size());
        for (var line : lines) {
            var d = line.data();
            var trips = d.trips();
            rows.add(StatementCells.withPalletCells(
                    List.of(
                            new Cell.Count(rows.size() + 1L),
                            StatementCells.time(d.completedAt()),
                            new Cell.Text(d.orderCode()),
                            StatementCells.text(d.customerRef()),
                            new Cell.Text(StatementCells.orderType(d.orderType())),
                            trips.isEmpty()
                                    ? StatementCells.text(d.tripCode())
                                    : StatementCells.joined(trips.stream()
                                            .map(StatementLineData.TripSummary::tripCode)
                                            .toList()),
                            trips.isEmpty()
                                    ? StatementCells.text(d.vehiclePlate())
                                    : StatementCells.joined(trips.stream()
                                            .map(StatementLineData.TripSummary::vehiclePlate)
                                            .toList()),
                            trips.isEmpty()
                                    ? StatementCells.text(d.vehicleTypeName())
                                    : StatementCells.joined(trips.stream()
                                            .map(StatementLineData.TripSummary::vehicleTypeName)
                                            .toList()),
                            StatementCells.joined(d.pickupPlaces()),
                            StatementCells.joined(d.deliveryPlaces()),
                            new Cell.Count(d.stopCount()),
                            StatementCells.amount(d.totalKm()),
                            StatementCells.ordersOnTrips(trips),
                            StatementCells.amount(d.loadedKm()),
                            StatementCells.amount(d.emptyKm()),
                            new Cell.Count(d.overnightCount()),
                            StatementCells.amount(d.weightKg()),
                            StatementCells.amount(d.volumeM3()),
                            StatementCells.count(d.packages()),
                            StatementCells.count(d.pallets()),
                            new Cell.Count(d.redeliveryCustomer()),
                            new Cell.Count(d.redeliveryCompany()),
                            new Cell.Text(d.lateCancel() ? "Có" : "Không"),
                            new Cell.Text(d.returnOrderIds().isEmpty() ? "" : "Có"),
                            new Cell.Text(StatementCells.result(d.orderStatus())),
                            StatementCells.notes(line.flags(), d.factFlags())),
                    pallets,
                    StatementCells.palletSum(d.stops(), true),
                    StatementCells.palletSum(d.stops(), false)));
        }
        return rows;
    }
}
