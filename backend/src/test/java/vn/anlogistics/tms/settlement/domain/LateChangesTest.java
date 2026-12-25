package vn.anlogistics.tms.settlement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import vn.anlogistics.tms.settlement.StatementSamples;
import vn.anlogistics.tms.settlement.domain.VersionDiff.FieldChange;

/** TC-401-U1 (ENG-401, BR-24): dòng dựng lại sau khi chốt khác dòng đã chốt ở đâu. */
class LateChangesTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final StatementVersionLine closed = withTrip(StatementSamples.line(1));

    @Test
    void BR24_sameLineHasNoLateChange() {
        assertThat(late(line -> {})).isEmpty();
    }

    @Test
    void BR24_kmQuantityAndTimesAreReportedWithOldAndNewValue() {
        var changes = late(line -> {
            data(line).put("totalKm", 150);
            data(line).put("packages", 200);
            data(line).put("completedAt", "2026-11-03T09:00:00Z");
            stop(line).put("completedAt", "2026-11-03T09:00:00Z");
        });

        assertThat(changes)
                .contains(
                        new FieldChange("packages", "220", "200"),
                        new FieldChange("completedAt", "2026-11-03T08:20:00Z", "2026-11-03T09:00:00Z"))
                .extracting(FieldChange::field)
                .containsExactlyInAnyOrder("totalKm", "packages", "completedAt", "stops");
        assertThat(changes)
                .filteredOn(c -> c.field().equals("totalKm"))
                .allSatisfy(c -> assertThat(c.after()).isEqualTo("150"));
    }

    @Test
    void DR03_redeliveryOnANewTripNamesTheTrip() {
        var changes = late(line -> {
            var trip = data(line).withArray("trips").addObject();
            trip.put("tripId", UUID.randomUUID().toString());
            trip.put("tripCode", "CX-2611-00020");
            trip.put("kind", "NORMAL");
            data(line).put("tripCode", "CX-2611-00020");
        });

        assertThat(changes)
                .contains(
                        new FieldChange("trips", "CX-2611-00008", "CX-2611-00008, CX-2611-00020"),
                        new FieldChange("tripCode", "CX-2611-00008", "CX-2611-00020"));
    }

    @Test
    void BR24_cancelReasonReturnOrdersAndFactFlagsAreCompared() {
        var changes = late(line -> {
            data(line).put("cancelReasonCode", "CUSTOMER_CANCELLED");
            data(line).withArray("returnOrderIds").add(UUID.randomUUID().toString());
            data(line).withArray("factFlags").removeAll().add("odometer_anomaly");
        });

        assertThat(changes)
                .extracting(FieldChange::field)
                .containsExactlyInAnyOrder("cancelReasonCode", "returnOrderIds", "factFlags");
    }

    @Test
    void BR24_fieldWithoutItsOwnRuleIsStillNamed() {
        assertThat(late(line -> data(line).put("tripKind", "OUTSOURCED")))
                .containsExactly(new FieldChange("tripKind", null, null));
    }

    @Test
    void BR24_proofReplacedAtAStopIsReportedWithoutEqualLookingValues() {
        assertThat(late(line -> ((ObjectNode) stop(line).withArray("proofs").get(0))
                        .put("proofId", UUID.randomUUID().toString())))
                .containsExactly(new FieldChange("stops", null, null));
    }

    @Test
    void BR24_flagOfTheLineIsCompared() {
        var changes = late(line -> line.withArray("flags").removeAll().add("backfilled"));

        assertThat(changes).containsExactly(new FieldChange("flags", "backfilled,edited", "backfilled"));
    }

    /** EP-013-V12: chứng từ gốc về sau khi chốt không phải sai lệch (chủ dự án, 2026-12-25). */
    @Test
    void BR24_paperworkStatusIsNotALateChange() {
        assertThat(late(line -> {
                    data(line).put("paperworkStatus", "RECEIVED_BY_OFFICE");
                    data(line).put("paperworkReceivedAt", "2026-12-02T03:00:00Z");
                }))
                .isEmpty();
    }

    /** EP-013-V14: tên địa điểm và loại xe đọc lại từ masterdata lúc dựng dòng. */
    @Test
    void BR24_renamedPlaceAndVehicleTypeAreNotLateChanges() {
        assertThat(late(line -> {
                    stop(line).put("placeName", "Tên mới");
                    data(line).withArray("deliveryPlaces").removeAll().add("Tên mới");
                    data(line).withArray("pickupPlaces").removeAll().add("Kho đổi tên");
                    data(line).put("vehicleTypeName", "Loại xe đổi tên");
                    ((ObjectNode) data(line).withArray("trips").get(0)).put("vehicleTypeName", "Loại xe đổi tên");
                }))
                .isEmpty();
    }

    @Test
    void BR24_otherVehicleTypeOnAnotherTripIsALateChange() {
        assertThat(late(line -> {
                    data(line).put("tripId", UUID.randomUUID().toString());
                    data(line).put("vehicleTypeName", "Xe 8 tấn");
                }))
                .extracting(FieldChange::field)
                .contains("vehicleTypeName");
    }

    /** EP-015-V04: dòng chốt trước khi có số đơn trên chuyến; trường mới không phải là thay đổi. */
    @Test
    void BR24_orderCountMissingInTheClosedLineIsNotALateChange() {
        var before = full(line -> {});
        var after = full(line -> ((ObjectNode) data(line).withArray("trips").get(0)).put("orderCount", 2));

        assertThat(after).isEqualTo(before); // cùng mã băm: sai lệch đã bỏ qua không mở lại
        assertThat(after.changes()).isEmpty();
        var reopened = change(
                closed, line -> ((ObjectNode) data(line).withArray("trips").get(0)).put("orderCount", 2));
        assertThat(VersionDiff.compare(1, List.of(closed), 2, List.of(reopened)).changedCount())
                .isZero();
        assertThat(Checksum.sha256(closed)).isNotEqualTo(Checksum.sha256(reopened));
        assertThat(JSON.writeValueAsString(closed)).doesNotContain("orderCount");
    }

    @Test
    void BR24_scaleOfANumberIsNotALateChange() {
        var stored = change(closed, line -> data(line).put("totalKm", new java.math.BigDecimal("100")));
        var rebuilt = change(closed, line -> data(line).put("totalKm", new java.math.BigDecimal("100.0")));

        var same = VersionDiff.lateChanges(stored, stored);

        assertThat(VersionDiff.lateChanges(stored, rebuilt)).isEqualTo(same);
        assertThat(same.changes()).isEmpty();
    }

    /** EP-013-V05: tên người nhận là dữ liệu cá nhân, chỉ ghi là có đổi. */
    @Test
    void BR24_recipientNameIsReportedWithoutItsValue() {
        var changes = late(line -> stop(line).put("recipientName", "Người nhận khác"));

        assertThat(changes).containsExactly(new FieldChange("recipientName", null, null));
        assertThat(late(line -> {
                            stop(line).put("recipientName", "Người nhận khác");
                            stop(line).put("completedAt", "2026-11-03T09:00:00Z");
                        })
                        .toString())
                .doesNotContain("Người nhận");
    }

    /** EP-013-R01: số vỏ pallet là một cột của bảng kê, Kế toán phải thấy giá trị. */
    @Test
    void BR24_palletsResultAndProofsOfAStopAreShown() {
        var changes = late(line -> {
            stop(line).put("palletsDelivered", 7);
            stop(line).put("palletsReturned", 5);
            stop(line).put("result", "DONE_WITH_ISSUES");
        });

        assertThat(changes).singleElement().satisfies(c -> {
            assertThat(c.field()).isEqualTo("stops");
            assertThat(c.after())
                    .contains("result=DONE_WITH_ISSUES", "palletsOut=7", "palletsBack=5", "proofs=")
                    .isNotEqualTo(c.before());
        });
    }

    /** EP-013-R01: hai thay đổi khác nhau không được coi là một dù phần mô tả giống nhau. */
    @Test
    void BR24_differentHiddenValuesHaveDifferentChecksums() {
        var first = full(line -> stop(line).put("recipientName", "Người nhận một"));
        var second = full(line -> stop(line).put("recipientName", "Người nhận hai"));

        assertThat(first.changes()).isEqualTo(second.changes());
        assertThat(first.lineChecksum()).isNotEqualTo(second.lineChecksum());
        assertThat(full(line -> stop(line).put("recipientName", "Người nhận một")))
                .isEqualTo(first);
    }

    /** Chứng từ và tên đọc lại từ masterdata không phải khác biệt nên cũng không đổi dấu vân tay. */
    @Test
    void BR24_checksumIgnoresPaperworkAndRenamedPlaces() {
        assertThat(full(line -> {
                    data(line).put("paperworkStatus", "RECEIVED_BY_OFFICE");
                    stop(line).put("placeName", "Tên mới");
                    data(line).withArray("deliveryPlaces").removeAll().add("Tên mới");
                    data(line).withArray("pickupPlaces").removeAll().add("Kho đổi tên");
                }))
                .isEqualTo(full(line -> {}));
    }

    /** EP-013-R06: điểm và chuyến của lần giao lại chưa có trong dòng đã chốt, tên của chúng vẫn đọc lại từ masterdata. */
    @Test
    void BR24_checksumIgnoresRenamedPlaceAndVehicleTypeOfARedelivery() {
        var tripId = UUID.randomUUID();
        var pointId = UUID.randomUUID();
        var first = full(line -> redeliver(line, tripId, pointId, "Kho A", "Thùng kín 5 tấn"));

        assertThat(first.changes()).extracting(FieldChange::field).contains("trips", "stops");
        assertThat(full(line -> redeliver(line, tripId, pointId, "Tên mới", "Thùng kín 5 tấn"))
                        .lineChecksum())
                .isEqualTo(first.lineChecksum());
        assertThat(full(line -> redeliver(line, tripId, pointId, "Kho A", "Loại xe đổi tên"))
                        .lineChecksum())
                .isEqualTo(first.lineChecksum());
        assertThat(full(line -> redeliver(line, UUID.randomUUID(), pointId, "Kho A", "Thùng kín 5 tấn"))
                        .lineChecksum())
                .isNotEqualTo(first.lineChecksum());
    }

    private static void redeliver(
            ObjectNode line, UUID tripId, UUID pointId, String placeName, String vehicleTypeName) {
        var stop = stop(line).deepCopy();
        stop.put("orderPointId", pointId.toString());
        stop.put("tripId", tripId.toString());
        stop.put("attemptNo", 2);
        stop.put("placeName", placeName);
        data(line).withArray("stops").add(stop);
        var trip = data(line).withArray("trips").addObject();
        trip.put("tripId", tripId.toString());
        trip.put("tripCode", "CX-2611-00020");
        trip.put("kind", "NORMAL");
        trip.put("vehicleTypeName", vehicleTypeName);
        data(line).put("tripId", tripId.toString());
        data(line).put("vehicleTypeName", vehicleTypeName);
    }

    private VersionDiff.LateChanges full(Consumer<ObjectNode> edit) {
        return VersionDiff.lateChanges(closed, change(closed, edit));
    }

    private List<FieldChange> late(Consumer<ObjectNode> edit) {
        return full(edit).changes();
    }

    /** Dòng mẫu không có tóm tắt chuyến: thêm chuyến của chính dòng. */
    private static StatementVersionLine withTrip(StatementVersionLine line) {
        return change(line, json -> {
            var trip = data(json).withArray("trips").addObject();
            trip.put("tripId", line.data().tripId().toString());
            trip.put("tripCode", line.data().tripCode());
            trip.put("kind", "NORMAL");
            trip.put("vehicleTypeName", line.data().vehicleTypeName());
        });
    }

    private static StatementVersionLine change(StatementVersionLine line, Consumer<ObjectNode> edit) {
        ObjectNode json = JSON.valueToTree(line);
        edit.accept(json);
        return JSON.treeToValue(json, StatementVersionLine.class);
    }

    private static ObjectNode data(ObjectNode line) {
        return (ObjectNode) line.get("data");
    }

    private static ObjectNode stop(ObjectNode line) {
        return (ObjectNode) data(line).withArray("stops").get(0);
    }
}
