package vn.anlogistics.tms.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.TripScenario;

/** P16-T03: giấy vận tải PDF (DSP-01, Đ-18, Đ-44). */
class WaybillPdfIT extends TripScenario {

    private String pdfText(Session session, String tripId) throws IOException {
        byte[] file = as(session)
                .get("/api/v1/trips/" + tripId + "/waybill.pdf")
                .then()
                .statusCode(200)
                .contentType("application/pdf")
                .header("Content-Disposition", containsString(".pdf"))
                .extract()
                .asByteArray();
        try (var pdf = Loader.loadPDF(file)) {
            // nhãn dài xuống dòng trong ô: gộp khoảng trắng trước khi so
            return new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
        }
    }

    @Test
    void DSP01_waybillHasRequiredFieldsAndNewVersionAfterReassign() throws IOException {
        var dispatcher = login("DISPATCHER");
        String trip = createTrip(dispatcher, order(dispatcher, customer()));
        assertThat(pdfText(dispatcher, trip)).contains("BẢN NHÁP", "Phiên bản 1", "Biển số xe", "—");

        UUID first = vehicle();
        assign(dispatcher, trip, driver(), first);
        String text = pdfText(dispatcher, trip);
        assertThat(text)
                .contains(
                        "GIẤY VẬN TẢI",
                        "Phiên bản 2",
                        "Mã chuyến",
                        "Đơn vị kinh doanh vận tải",
                        "Số giấy phép kinh doanh vận tải",
                        "Họ tên lái xe",
                        "Hành trình",
                        "Người thuê vận tải",
                        "51C-" + first.toString().substring(0, 8));

        UUID second = vehicle();
        assign(dispatcher, trip, driver(), second);
        assertThat(pdfText(dispatcher, trip))
                .contains("Phiên bản 3", "51C-" + second.toString().substring(0, 8));
    }

    @Test
    void DSP01_outsourcedWaybillUsesCarrierPlate() throws IOException {
        var dispatcher = login("DISPATCHER");
        String trip = createOutsourcedTrip(dispatcher, carrier(), order(dispatcher, customer()));

        assertThat(pdfText(dispatcher, trip)).contains("51C-999.99");
    }

    /** Đổi biển số nhà xe của chuyến thuê ngoài là đổi nội dung giấy: lên phiên bản (Đ-18). */
    @Test
    void DSP01_changingCarrierPlateMakesNewWaybillVersion() throws IOException {
        var dispatcher = login("DISPATCHER");
        UUID carrier = carrier();
        String order = order(dispatcher, customer());
        String trip = createOutsourcedTrip(dispatcher, carrier, order);
        assertThat(pdfText(dispatcher, trip)).contains("Phiên bản 1");

        updateCarrierPlate(dispatcher, trip, order, carrier, "51C-888.88");
        assertThat(pdfText(dispatcher, trip)).contains("Phiên bản 2", "51C-888.88");

        // lưu lại y nguyên không tạo phiên bản mới
        updateCarrierPlate(dispatcher, trip, order, carrier, "51C-888.88");
        assertThat(pdfText(dispatcher, trip)).contains("Phiên bản 2");
    }

    private void updateCarrierPlate(Session dispatcher, String trip, String order, UUID carrier, String plate) {
        as(dispatcher)
                .body(Map.of(
                        "orderIds", List.of(order),
                        "outsource", outsource(carrier, plate),
                        "version", tripVersion(dispatcher, trip)))
                .put("/api/v1/trips/" + trip)
                .then()
                .statusCode(200);
    }

    @Test
    void DSP01_waybillOfUnknownTripIsNotFound() {
        as(login("DISPATCHER"))
                .get("/api/v1/trips/" + UUID.randomUUID() + "/waybill.pdf")
                .then()
                .statusCode(404);
    }
}
