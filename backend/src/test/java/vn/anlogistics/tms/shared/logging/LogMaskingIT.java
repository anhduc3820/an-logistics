package vn.anlogistics.tms.shared.logging;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.TestWebSecurityConfig;

/** Log JSON không chứa số điện thoại đầy đủ, có requestId (tab 7 § Bảo mật ứng dụng, tab 8 § Giám sát). */
@Import(TestWebSecurityConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class LogMaskingIT extends IntegrationTestBase {

    @LocalServerPort
    int port;

    @Test
    void phoneNumbersAreMaskedInJsonLogs(CapturedOutput output) {
        given().port(port).header("X-Request-Id", "log-test-1").get("/api/v1/test-errors/log-phone");

        assertThat(output.getOut()).contains("+84****4567").doesNotContain("+84901234567");
        assertThat(output.getOut()).contains("\"requestId\":\"log-test-1\"");
    }
}
