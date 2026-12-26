package vn.anlogistics.tms.masterdata.application;

import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Giờ nhận hàng lưu ở cột {@code jsonb} và chỉ để hiển thị: kiểm là JSON, không kiểm nội dung (Đ-77). */
final class ReceivingHours {

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private ReceivingHours() {}

    static void requireJson(@Nullable String text) {
        if (text == null || isJson(text)) {
            return;
        }
        throw new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED,
                List.of(new FieldViolation("receivingHoursJson", "INVALID_JSON", "Giờ nhận hàng sai định dạng JSON")));
    }

    private static boolean isJson(String text) {
        try {
            return !JSON.readTree(text).isMissingNode();
        } catch (JacksonException ex) {
            return false;
        }
    }
}
