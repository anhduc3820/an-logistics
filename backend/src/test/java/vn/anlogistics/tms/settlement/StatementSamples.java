package vn.anlogistics.tms.settlement;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import vn.anlogistics.tms.settlement.domain.LineFlags;
import vn.anlogistics.tms.settlement.domain.StatementLineData;
import vn.anlogistics.tms.settlement.domain.StatementVersionLine;

/** Dòng bảng kê giả cho kiểm thử mẫu và bộ ghi file. */
public final class StatementSamples {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private StatementSamples() {}

    /** Bản sao của dòng sau khi sửa trên JSON, vì bản ghi có quá nhiều trường để dựng lại. */
    public static StatementVersionLine change(StatementVersionLine line, Consumer<ObjectNode> edit) {
        ObjectNode json = JSON.valueToTree(line);
        edit.accept(json);
        return JSON.treeToValue(json, StatementVersionLine.class);
    }

    public static StatementVersionLine line(int n) {
        return line(n, null, null);
    }

    /** Dòng có số pallet giao và vỏ thu về ở điểm giao (BR-33, Đ-50). */
    public static StatementVersionLine line(int n, Integer palletsDelivered, Integer palletsReturned) {
        var done = Instant.parse("2026-11-03T08:20:00Z");
        var stop = new StatementLineData.StopDetail(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "CX-2611-00008",
                "51C-000.01",
                "DELIVERY",
                2,
                1,
                "Đại lý Bình Dương – đường Nguyễn Thị Minh Khai",
                done,
                done,
                done,
                done,
                15,
                45,
                "HIRED",
                "Người nhận Ưu Đãi",
                "DONE_WITH_ISSUES",
                true,
                List.of(new StatementLineData.ProofRef(UUID.randomUUID(), "PHOTO", "proofs/a.jpg")),
                palletsDelivered,
                palletsReturned);
        var data = new StatementLineData(
                UUID.randomUUID(),
                "DH-2611-%05d".formatted(n),
                "PO-7781",
                "DELIVERY",
                "DONE",
                done,
                false,
                null,
                null,
                null,
                List.of(),
                UUID.randomUUID(),
                "CX-2611-00008",
                "NORMAL",
                false,
                "51C-000.01",
                "Thùng kín 5 tấn",
                List.of(),
                List.of("Kho Long Hậu"),
                List.of("Đại lý Bình Dương", "Đại lý Biên Hoà"),
                3,
                new BigDecimal("8450.5"),
                new BigDecimal("96.2"),
                null,
                0,
                new BigDecimal("4850"),
                new BigDecimal("18.5"),
                220,
                8,
                0,
                0,
                List.of("distance_unavailable"),
                null,
                null,
                List.of(stop));
        return new StatementVersionLine(
                data.orderId(), data.tripId(), List.of(LineFlags.EDITED, LineFlags.BACKFILLED), data);
    }
}
