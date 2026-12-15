package vn.anlogistics.tms.shared;

import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Không cho ứng dụng khởi động ở prod khi còn cấu hình bản giả lập của một tích hợp (P20). */
@Component
class FakeAdapterGuard {

    private static final Map<String, String> FAKES = Map.of(
            "tms.geocoding.provider", "fake",
            "tms.push.sender", "memory",
            "tms.mail.sender", "memory",
            "tms.tracking.provider", "simulated");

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
    }
}
