package vn.anlogistics.tms.shared;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Không cho ứng dụng khởi động ở prod khi còn cấu hình bản giả lập của một tích hợp (P20), khi tệp không lưu trên S3
 * (ENG-001), hoặc khi trạng thái của một tích hợp chưa được viết rõ (ENG-504): {@code none} là một lựa chọn hợp lệ,
 * còn thiếu biến hay gõ sai thì trước đây âm thầm thành "tắt".
 */
@Component
class FakeAdapterGuard {

    private static final Map<String, String> FAKES = Map.of(
            "tms.geocoding.provider", "fake",
            "tms.push.sender", "memory",
            "tms.mail.sender", "memory",
            "tms.tracking.provider", "simulated");

    /**
     * Đọc thẳng biến môi trường vì {@code application.yaml} có giá trị mặc định che mất biến bị thiếu. Nguồn vị trí chỉ
     * có {@code none} cho tới khi chốt nhà cung cấp (ADR-08): thêm giá trị ở đây khi có adapter thật.
     */
    private static final Map<String, Set<String>> INTEGRATION_STATES = Map.of(
            "TMS_PUSH_SENDER", Set.of("none", "webpush"),
            "TMS_MAIL_SENDER", Set.of("none", "ses"),
            "TMS_TRACKING_PROVIDER", Set.of("none"),
            "TMS_GEOCODING_PROVIDER", Set.of("none", "vietmap"));

    FakeAdapterGuard(Environment environment) {
        if (!"prod".equals(environment.getProperty("tms.env"))) {
            return;
        }
        FAKES.forEach((key, fake) -> {
            // @ConditionalOnProperty so havingValue không phân biệt hoa thường
            if (fake.equalsIgnoreCase(environment.getProperty(key))) {
                throw new IllegalStateException("Môi trường prod không được dùng bản giả: " + key + "=" + fake);
            }
        });
        String storageMode = environment.getProperty("tms.storage.mode");
        if (!"s3".equalsIgnoreCase(storageMode)) {
            throw new IllegalStateException("Môi trường prod phải lưu tệp trên S3: tms.storage.mode=" + storageMode);
        }
        INTEGRATION_STATES.forEach((variable, allowed) -> {
            if (!allowed.contains(state(environment, variable))) {
                throw new IllegalStateException("Môi trường prod cần " + variable + " là một trong " + allowed);
            }
        });
        if ("ses".equals(state(environment, "TMS_MAIL_SENDER"))) {
            requireValue(environment, "tms.mail.from");
        }
        if ("webpush".equals(state(environment, "TMS_PUSH_SENDER"))) {
            requireValue(environment, "tms.push.vapid.public-key");
            requireValue(environment, "tms.push.vapid.private-key");
        }
    }

    private static String state(Environment environment, String variable) {
        return environment.getProperty(variable, "").toLowerCase(Locale.ROOT);
    }

    /** Lỗi chỉ nêu tên khoá, không bao giờ nêu giá trị. */
    private static void requireValue(Environment environment, String key) {
        if (environment.getProperty(key, "").isBlank()) {
            throw new IllegalStateException("Môi trường prod thiếu giá trị cho " + key);
        }
    }
}
