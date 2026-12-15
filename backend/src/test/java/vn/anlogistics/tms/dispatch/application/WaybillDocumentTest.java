package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTrip;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTripOperator;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTripOrder;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTripStop;
import vn.anlogistics.tms.dispatch.DispatchApi.DriverTripTask;

/** Giấy vận tải PDF phải khớp màn hình trên app (Đ-18, DSP-01). */
class WaybillDocumentTest {

    private static final UUID CARRIED = UUID.randomUUID();
    private static final UUID DROPPED = UUID.randomUUID();

    @Test
    void waybill_javaFieldsMatchDomainPackage() throws IOException {
        var json = JsonMapper.builder()
                .build()
                .readValue(Files.readString(Path.of("../frontend/packages/domain/src/waybill-fields.json")), Map.class);
        var document = WaybillDocument.from(trip("51C-000.01", "Tài xế Thử"));

        assertThat(pairs(document.rows())).isEqualTo(json.get("trip"));
        assertThat(pairs(document.orders().getFirst().rows())).isEqualTo(json.get("order"));
    }

    private static List<Map<String, String>> pairs(List<WaybillDocument.Row> rows) {
        return rows.stream()
                .map(r -> Map.of("key", r.key(), "label", r.label()))
                .toList();
    }

    @Test
    void waybill_formatsValuesLikeTheApp() {
        var document = WaybillDocument.from(trip("51C-000.01", "Tài xế Thử"));

        assertThat(document.version()).isEqualTo(3);
        assertThat(value(document.rows(), "plannedStartAt")).isEqualTo("09/12/2026 07:00");
        var order = document.orders().getFirst().rows();
        assertThat(value(order, "totalWeightKg")).isEqualTo("8.450,5 kg");
        assertThat(value(order, "totalVolumeM3")).isEqualTo("12,125 m³");
        assertThat(value(order, "totalPackages")).isEqualTo("1.200");
    }

    @Test
    void waybill_skipsCancelledStopsAndTheirOrders() {
        var document = WaybillDocument.from(trip("51C-000.01", "Tài xế Thử"));

        assertThat(document.route()).containsExactly("Điểm đầu", "Điểm cuối");
        assertThat(document.orders()).extracting(WaybillDocument.Order::code).containsExactly("DH-1");
    }

    @Test
    void waybill_missingValuePrintsDash() {
        var document = WaybillDocument.from(trip(null, null));

        assertThat(value(document.rows(), "vehiclePlate")).isEqualTo("—");
        assertThat(value(document.rows(), "driverName")).isEqualTo("—");
        assertThat(value(document.rows(), "plannedEndAt")).isEqualTo("—");
    }

    private static String value(List<WaybillDocument.Row> rows, String key) {
        return rows.stream()
                .filter(r -> r.key().equals(key))
                .findFirst()
                .orElseThrow()
                .value();
    }

    private static DriverTrip trip(String plate, String driver) {
        return new DriverTrip(
                UUID.randomUUID(),
                "CH-1",
                "DISPATCHED",
                3,
                Instant.parse("2026-12-09T00:00:00Z"),
                null,
                null,
                null,
                null,
                new DriverTripOperator("Công ty Mẫu", "GP-1", null, null),
                plate,
                null,
                driver,
                List.of(order(CARRIED, "DH-1"), order(DROPPED, "DH-2")),
                List.of(
                        stop(2, "Điểm cuối", "PENDING", CARRIED),
                        stop(1, "Điểm đầu", "PENDING", CARRIED),
                        stop(3, "Điểm đã huỷ", "CANCELLED", DROPPED)));
    }

    private static DriverTripOrder order(UUID id, String code) {
        return new DriverTripOrder(
                id,
                code,
                "Khách A",
                "HD-9",
                "Gạo",
                new BigDecimal("8450.50"),
                new BigDecimal("12.125"),
                1200,
                List.of());
    }

    private static DriverTripStop stop(int seq, String address, String status, UUID orderId) {
        var task = new DriverTripTask(
                UUID.randomUUID(),
                orderId,
                null,
                status.equals("CANCELLED") ? "CANCELLED" : "PENDING",
                null,
                null,
                0,
                false,
                false,
                false,
                false,
                false,
                null,
                null,
                null,
                null);
        return new DriverTripStop(
                UUID.randomUUID(), seq, null, address, null, null, null, status, null, null, null, null, List.of(task));
    }
}
