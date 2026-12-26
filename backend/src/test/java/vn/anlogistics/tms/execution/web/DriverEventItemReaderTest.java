package vn.anlogistics.tms.execution.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.swagger.v3.core.converter.ModelConverters;
import jakarta.validation.Validation;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.execution.application.ProcessDriverEventsBatchUseCase.InvalidEvent;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

/** Mỗi sự kiện trong lô được đọc riêng, cùng quy tắc chặt như cả yêu cầu (ENG-010, EP-003-T03). */
class DriverEventItemReaderTest {

    private static final String ID = "0193a6d2-1a00-7c41-8a55-3e9d2f0b7a11";
    private static final String TIME = "\"deviceTime\": \"2026-12-22T02:00:00Z\"";

    private final JsonMapper json = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private final DriverEventItemReader reader = new DriverEventItemReader(
            json, Validation.buildDefaultValidatorFactory().getValidator());

    @Test
    void readsAValidItem() {
        var read = read("{\"eventId\": \"" + ID + "\", \"type\": \"STOP_ARRIVED\", " + TIME
                + ", \"location\": {\"lat\": 10.5, \"lon\": 106.5, \"accuracyM\": 12},"
                + " \"payload\": {\"a\": 1.5, \"b\": [\"x\"]}}");

        assertThat(read.invalid()).isEmpty();
        var event = read.valid().getFirst();
        assertThat(event.eventId()).hasToString(ID);
        assertThat(event.location()).isNotNull();
        assertThat(event.payload()).containsEntry("a", 1.5).containsEntry("b", List.of("x"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"eventId\": \"" + ID + "\", \"type\": \"X\", " + TIME + ", \"extra\": 1}",
                "{\"eventId\": \"" + ID + "\", \"type\": \"X\", \"deviceTime\": \"yesterday\"}",
                "{\"eventId\": \"" + ID + "\", \"type\": \"X\", " + TIME + ", \"tripId\": \"abc\"}"
            })
    void unknownFieldOrWrongTypeRefusesOnlyTheItem(String item) {
        assertThat(read(item).invalid()).extracting(InvalidEvent::code).containsExactly(ErrorCode.MALFORMED_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"eventId\": \"" + ID + "\", \"type\": \"X\"}",
                "{\"eventId\": \"" + ID + "\", \"type\": \" \", " + TIME + "}",
                "{\"eventId\": \"" + ID + "\", \"type\": \"X\", " + TIME + ", \"location\": {\"lat\": 1.5}}"
            })
    void missingRequiredFieldRefusesOnlyTheItem(String item) {
        assertThat(read(item).invalid()).extracting(InvalidEvent::code).containsExactly(ErrorCode.VALIDATION_FAILED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"type\": \"X\"}", "{\"eventId\": \"abc\"}", "{\"eventId\": null}", "null", "5"})
    void itemWithoutReadableIdRefusesTheRequest(String item) {
        assertThatThrownBy(() -> read(item))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.MALFORMED_REQUEST));
    }

    /** Hợp đồng ở api/openapi.yaml không đổi dù máy chủ đọc từng phần tử dạng cây JSON. */
    @Test
    void openApiSchemaStillDescribesTheItems() {
        var schemas = ModelConverters.getInstance(true).readAll(DriverEventsController.DriverEventsBatchRequest.class);

        var events = (io.swagger.v3.oas.models.media.Schema<?>)
                schemas.get("DriverEventsBatchRequest").getProperties().get("events");
        assertThat(events.getItems().get$ref()).isEqualTo("#/components/schemas/DriverEventItemRequest");
        assertThat(events.getMaxItems()).isEqualTo(50);
        assertThat(schemas)
                .containsOnlyKeys("DriverEventsBatchRequest", "DriverEventItemRequest", "DriverEventLocationInput");
        assertThat(schemas.get("DriverEventItemRequest").getRequired())
                .containsExactlyInAnyOrder("deviceTime", "eventId", "type");
    }

    /** Đ-62: phần tử của yêu cầu bàn giao không bao giờ làm hỏng cả yêu cầu, và hợp đồng chỉ bắt buộc mã sự kiện. */
    @Test
    void TC102U2_handoverRequestAcceptsAnyItem() {
        var request = json.readValue(
                "{\"deviceId\": \"" + ID + "\", \"events\": [{\"extra\": 1}, null, 5, {\"deviceTime\": \"x\"}]}",
                DriverEventsController.UndeliverableEventsRequest.class);
        var schemas =
                ModelConverters.getInstance(true).readAll(DriverEventsController.UndeliverableEventsRequest.class);

        assertThat(request.events()).hasSize(4);
        assertThat(schemas.get("UndeliverableEventRequest").getRequired()).containsExactly("eventId");
    }

    private DriverEventItemReader.Items read(String item) {
        var items = new ArrayList<Object>();
        items.add(json.readValue(item, Object.class));
        return reader.read(items);
    }

    /** Đ-77: PostgreSQL không lưu được U+0000; bỏ ký tự đó đi thay vì mất sự kiện (SOS, sự cố). */
    @Test
    void nulCharactersAreDroppedInsteadOfLosingTheEvent() {
        var read = read("{\"eventId\": \"" + ID + "\", \"type\": \"SOS_RAISED\", " + TIME
                + ", \"payload\": {\"note\": \"tai\\u0000 nạn\", \"list\": [\"a\\u0000\"]}}");

        assertThat(read.valid().getFirst().payload())
                .containsEntry("note", "tai nạn")
                .containsEntry("list", List.of("a"));
    }
}
