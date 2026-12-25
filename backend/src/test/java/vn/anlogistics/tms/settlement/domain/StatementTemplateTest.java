package vn.anlogistics.tms.settlement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ObjectNode;
import vn.anlogistics.tms.settlement.StatementSamples;
import vn.anlogistics.tms.settlement.domain.StatementTemplate.Cell;

class StatementTemplateTest {

    @Test
    void everyRowHasOneCellPerHeader() {
        for (var code : List.of("STANDARD", "BY_STOP")) {
            var template = StatementTemplate.of(code);
            var rows = template.rows(List.of(StatementSamples.line(1), StatementSamples.line(2)));
            assertThat(template.code()).isEqualTo(code);
            assertThat(template.title()).isNotBlank();
            assertThat(rows).hasSize(2).allSatisfy(r -> assertThat(r).hasSameSizeAs(template.headers()));
        }
    }

    @Test
    void byOrderMarksEditedBackfilledAndMissingDistance() {
        var row = new ByOrderTemplate().rows(List.of(StatementSamples.line(1))).getFirst();
        assertThat(row)
                .contains(
                        new Cell.Text("Giao hàng"),
                        new Cell.Amount(new BigDecimal("8450.5")),
                        new Cell.Text("Đại lý Bình Dương; Đại lý Biên Hoà"));
        assertThat(row.getLast()).isEqualTo(new Cell.Text("Có số liệu đã sửa; Nhập bù; Thiếu quãng đường thiết bị"));
        assertThat(row.get(14)).isEqualTo(Cell.EMPTY);
    }

    /** TC-412-U1: km là của cả chuyến, nên tên cột nói rõ và số đơn chạy chung nằm ngay cạnh. */
    @Test
    void byOrderSaysThatTripKmIsShared() {
        var headers = new ByOrderTemplate().headers();
        int km = headers.indexOf("Km chuyến (chung)");
        assertThat(headers).doesNotContain("Tổng km");
        assertThat(headers.get(km + 1)).isEqualTo("Số đơn trên chuyến");

        var row = new ByOrderTemplate().rows(List.of(withTrips(2))).getFirst();
        assertThat(row.get(km + 1)).isEqualTo(new Cell.Count(2));
        row = new ByOrderTemplate().rows(List.of(withTrips(2, null))).getFirst();
        assertThat(row.get(km + 1)).isEqualTo(new Cell.Text("2; ?"));
        row = new ByOrderTemplate().rows(List.of(withTrips((Integer) null))).getFirst();
        assertThat(row.get(km + 1)).isEqualTo(Cell.EMPTY);
    }

    /** TC-116-U2: hai mẫu đều nói là không ghi nhận, không điền "Kho". */
    @Test
    void bothTemplatesSayThatTheHandlerWasNotRecorded() {
        var line = StatementSamples.change(StatementSamples.line(1), root -> {
            var data = (ObjectNode) root.get("data");
            data.withArray("factFlags").removeAll().add("handled_by_missing");
            ((ObjectNode) data.withArray("stops").get(0)).putNull("handledBy");
        });

        assertThat(new ByStopTemplate().rows(List.of(line)).getFirst())
                .contains(new Cell.Text("Không ghi nhận"))
                .doesNotContain(new Cell.Text("Kho"));
        assertThat(new ByOrderTemplate().rows(List.of(line)).getFirst().getLast())
                .isEqualTo(new Cell.Text("Có số liệu đã sửa; Nhập bù; Không ghi nhận người bốc xếp"));

        var failed = StatementSamples.change(
                line, root -> ((ObjectNode) root.get("data").withArray("stops").get(0)).put("result", "FAILED"));
        assertThat(new ByStopTemplate().rows(List.of(failed)).getFirst())
                .doesNotContain(new Cell.Text("Không ghi nhận"));
    }

    private static StatementVersionLine withTrips(Integer... orderCounts) {
        return StatementSamples.change(StatementSamples.line(1), root -> {
            var trips = ((ObjectNode) root.get("data")).withArray("trips").removeAll();
            for (int i = 0; i < orderCounts.length; i++) {
                var trip = trips.addObject();
                trip.put("tripId", UUID.randomUUID().toString());
                trip.put("tripCode", "CX-" + i);
                trip.put("kind", "NORMAL");
                if (orderCounts[i] != null) {
                    trip.put("orderCount", orderCounts[i]);
                }
            }
        });
    }

    @Test
    void byStopShowsHandlerResultAndPhotos() {
        var row = new ByStopTemplate().rows(List.of(StatementSamples.line(1))).getFirst();
        assertThat(row).contains(new Cell.Text("Thuê ngoài"), new Cell.Text("Hoàn thành có ngoại lệ"));
        assertThat(row.get(16))
                .isInstanceOfSatisfying(
                        Cell.Photos.class, p -> assertThat(p.proofs()).hasSize(1));
    }

    @Test
    void byStopKeepsLateCancelledOrderWithoutStops() {
        var base = StatementSamples.line(1).data();
        var data = new StatementLineData(
                base.orderId(),
                base.orderCode(),
                null,
                "RETURN",
                "CANCELLED",
                null,
                true,
                "OTHER",
                null,
                null,
                List.of(UUID.randomUUID()),
                null,
                null,
                null,
                false,
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                0,
                null,
                null,
                null,
                0,
                null,
                null,
                null,
                null,
                0,
                0,
                List.of(),
                null,
                (Instant) null,
                List.of());
        var line = new StatementVersionLine(data.orderId(), null, List.of(LineFlags.LATE_ENTRY), data);

        var byStop = new ByStopTemplate().rows(List.of(line));
        var byOrder = new ByOrderTemplate().rows(List.of(line)).getFirst();

        assertThat(byStop).singleElement().satisfies(r -> {
            assertThat(r.get(15)).isEqualTo(new Cell.Text("Đã huỷ"));
            assertThat(r.get(17)).isEqualTo(new Cell.Text("Vào kỳ muộn"));
        });
        assertThat(byOrder).contains(new Cell.Text("Trả hàng"), new Cell.Text("Có"), new Cell.Text("Đã huỷ"));
    }

    @Test
    void unknownTemplateIsRejected() {
        assertThat(StatementTemplate.isKnown("X")).isFalse();
        assertThatThrownBy(() -> StatementTemplate.of("X")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void BR33_palletColumnsAppearOnlyWhenStatementHasPalletCounts() {
        var plain = List.of(StatementSamples.line(1));
        var withPallets = List.of(StatementSamples.line(1, 12, 10));
        for (var template : List.of(new ByOrderTemplate(), new ByStopTemplate())) {
            assertThat(template.headers(plain)).isEqualTo(template.headers());
            assertThat(template.headers(withPallets))
                    .hasSize(template.headers().size() + 3)
                    .containsSequence("Pallet giao", "Vỏ pallet thu về", "Chênh lệch vỏ");
            assertThat(template.headers(withPallets).getLast()).isEqualTo("Ghi chú dữ liệu");
            assertThat(template.rows(plain).getFirst()).hasSameSizeAs(template.headers(plain));
            assertThat(template.rows(withPallets).getFirst()).hasSameSizeAs(template.headers(withPallets));
        }
    }

    @Test
    void BR33_showsDeliveredReturnedAndDifference() {
        var rows = new ByStopTemplate().rows(List.of(StatementSamples.line(1, 12, 10)));
        var row = rows.getFirst();
        int at = row.size() - 4;
        assertThat(row.subList(at, at + 3)).containsExactly(new Cell.Count(12), new Cell.Count(10), new Cell.Count(2));
        var byOrder = new ByOrderTemplate()
                .rows(List.of(StatementSamples.line(1, 12, 0)))
                .getFirst();
        assertThat(byOrder.subList(byOrder.size() - 4, byOrder.size() - 1))
                .containsExactly(new Cell.Count(12), new Cell.Count(0), new Cell.Count(12));
    }

    @Test
    void BR33_missingCountsLeaveDifferenceEmpty() {
        var row = new ByStopTemplate()
                .rows(List.of(StatementSamples.line(1, 5, null)))
                .getFirst();
        assertThat(row.get(row.size() - 2)).isEqualTo(Cell.EMPTY);
    }
}
