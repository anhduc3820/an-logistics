package vn.anlogistics.tms.order.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.SourceChannel;
import vn.anlogistics.tms.order.infrastructure.OrderStore;

class OrdersExcelWriterTest {

    private static OrderStore.OrderRow row(int i) {
        return new OrderStore.OrderRow(
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                String.format("DH-2612-%05d", i),
                OrderType.DELIVERY,
                UUID.randomUUID(),
                null,
                "REF-" + i,
                SourceChannel.PHONE,
                null,
                null,
                null,
                null,
                null,
                new BigDecimal("1250.50"),
                new BigDecimal("12.500"),
                10,
                2,
                false,
                false,
                OrderStatus.UNASSIGNED,
                null,
                null,
                null,
                null,
                false,
                null,
                Instant.parse("2026-12-06T01:00:00Z"),
                Instant.parse("2026-12-06T01:00:00Z"),
                0L);
    }

    @Test
    void exports50000RowsWithStreamingWorkbook() throws Exception {
        long before = usedMemory();

        byte[] file = OrdersExcelWriter.write(sink -> {
            for (int i = 1; i <= 50_000; i++) {
                sink.accept(row(i));
            }
        });

        long growthMb = (usedMemory() - before) / (1024 * 1024);
        assertThat(file.length).isGreaterThan(1_000_000);
        try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(file))) {
            var sheet = wb.getSheetAt(0);
            assertThat(sheet.getLastRowNum()).isEqualTo(50_000);
            assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("DH-2612-00001");
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Mã đơn");
        }
        // Dòng không nằm cả trong bộ nhớ: chỉ giữ cửa sổ 100 dòng + tệp xlsx kết quả
        assertThat(growthMb).isLessThan(300);
    }

    @Test
    void stopTaskStatusMapping() {
        assertThat(StopTaskChangedListener.mapStatus("PENDING", "DISPATCHED")).isEqualTo(OrderPointStatus.PLANNED);
        assertThat(StopTaskChangedListener.mapStatus("PENDING", "IN_PROGRESS")).isEqualTo(OrderPointStatus.IN_PROGRESS);
        assertThat(StopTaskChangedListener.mapStatus("PENDING", null)).isEqualTo(OrderPointStatus.UNPLANNED);
        assertThat(StopTaskChangedListener.mapStatus("DONE", "IN_PROGRESS")).isEqualTo(OrderPointStatus.DONE);
        assertThat(StopTaskChangedListener.mapStatus("DONE_WITH_ISSUES", "IN_PROGRESS"))
                .isEqualTo(OrderPointStatus.DONE_WITH_ISSUES);
        assertThat(StopTaskChangedListener.mapStatus("FAILED", "IN_PROGRESS")).isEqualTo(OrderPointStatus.FAILED);
        assertThat(StopTaskChangedListener.mapStatus("TRANSFERRED", "TRANSFERRED"))
                .isEqualTo(OrderPointStatus.UNPLANNED);
        assertThat(StopTaskChangedListener.mapStatus("CANCELLED", "CANCELLED")).isEqualTo(OrderPointStatus.UNPLANNED);
    }

    private static long usedMemory() {
        System.gc();
        var rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }
}
