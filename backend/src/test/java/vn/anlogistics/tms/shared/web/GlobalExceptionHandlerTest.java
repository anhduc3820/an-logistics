package vn.anlogistics.tms.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.SQLException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Dữ liệu gửi lên mà CSDL không nhận, và lỗi chuẩn của Spring MVC, đều là Problem Details có {@code code} (Đ-77). */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new SampleController())
            .setControllerAdvice(handler)
            .build();

    @RestController
    static class SampleController {
        @GetMapping("/sample")
        String sample(@RequestParam UUID orderId) {
            return orderId.toString();
        }
    }

    /** 22003 số quá lớn, 22001 chữ quá dài, 22021 U+0000, 22P02 và 22P05 JSON sai, 22023 trình điều khiển từ chối U+0000. */
    @ParameterizedTest
    @ValueSource(strings = {"22001", "22003", "22021", "22023", "22P02", "22P05"})
    void valueRefusedByTheDatabaseIs422WithoutEchoingIt(String sqlState) {
        ProblemDetail body = bodyFor(sqlState);

        assertThat(body.getStatus()).isEqualTo(422);
        assertThat(body.getProperties()).containsEntry("code", "VALIDATION_FAILED");
        assertThat(body.getDetail()).isNotBlank().doesNotContain("0901234567");
    }

    /** Vi phạm ràng buộc là lỗi của ứng dụng: vẫn 500 để cảnh báo bắt được. */
    @ParameterizedTest
    @ValueSource(strings = {"23502", "23514", "22012"})
    void otherDatabaseErrorsStay500(String sqlState) {
        assertThat(bodyFor(sqlState).getStatus()).isEqualTo(500);
    }

    private ProblemDetail bodyFor(String sqlState) {
        var error = new DataIntegrityViolationException("x", new SQLException("value 0901234567", sqlState));
        var body = handler.unexpected(error).getBody();
        assertThat(body).isNotNull();
        return body;
    }

    @Test
    void missingParameterHasCodeAndNamesTheParameter() throws Exception {
        mvc.perform(get("/sample"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.errors[0].field").value("orderId"));
    }

    @Test
    void wrongTypeStillHasCode() throws Exception {
        mvc.perform(get("/sample").param("orderId", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void otherSpringErrorsKeepTheirProblemBody() throws Exception {
        mvc.perform(post("/sample"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }
}
