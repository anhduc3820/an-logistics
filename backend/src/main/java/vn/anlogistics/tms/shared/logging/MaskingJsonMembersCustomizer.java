package vn.anlogistics.tms.shared.logging;

import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer;

/**
 * Che số điện thoại trong mọi chuỗi của log JSON, kể cả thông điệp, MDC và stack trace (tab 7 § Bảo mật ứng dụng).
 * Khai báo qua {@code logging.structured.json.customizer}.
 */
public class MaskingJsonMembersCustomizer implements StructuredLoggingJsonMembersCustomizer<Object> {

    @Override
    public void customize(JsonWriter.Members<Object> members) {
        members.applyingValueProcessor(JsonWriter.ValueProcessor.of(String.class, PhoneMasker::mask));
    }
}
