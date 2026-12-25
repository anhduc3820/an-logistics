package vn.anlogistics.tms.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Problem Details RFC 9457 {type,title,status,detail,code,errors[],requestId} (tab 4 § Quy ước API, § Mã lỗi). */
class ProblemDetailsFactoryTest {

    @Test
    void businessViolationCarriesCodeErrorsAndRequestId() {
        var problem = ProblemDetailsFactory.of(
                ErrorCode.VEHICLE_NOT_ELIGIBLE,
                null,
                List.of(new FieldViolation("vehicleId", "OVER_CAPACITY", "Tải vượt tải trọng")),
                "req-1");

        assertThat(problem.getStatus()).isEqualTo(422);
        assertThat(problem.getType()).isEqualTo(URI.create("https://tms.anlogistics.vn/errors/vehicle-not-eligible"));
        assertThat(problem.getTitle()).isEqualTo("Unprocessable Content");
        assertThat(problem.getProperties())
                .containsEntry("code", "VEHICLE_NOT_ELIGIBLE")
                .containsEntry("requestId", "req-1")
                .containsEntry(
                        "errors",
                        List.of(Map.of(
                                "field", "vehicleId", "code", "OVER_CAPACITY", "message", "Tải vượt tải trọng")));
    }

    @Test
    void internalErrorExposesOnlyCodeAndRequestId() {
        var problem = ProblemDetailsFactory.internalError("req-2");

        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(problem.getDetail()).isNull();
        assertThat(problem.getProperties()).containsOnlyKeys("code", "requestId");
        assertThat(problem.getProperties()).containsEntry("code", "INTERNAL_ERROR");
    }

    @Test
    void everyErrorCodeHasTheStatusOfTab4() {
        assertThat(ErrorCode.MALFORMED_REQUEST.status()).isEqualTo(400);
        assertThat(ErrorCode.SESSION_REVOKED.status()).isEqualTo(401);
        assertThat(ErrorCode.FORBIDDEN.status()).isEqualTo(403);
        assertThat(ErrorCode.PASSWORD_CHANGE_REQUIRED.status()).isEqualTo(403);
        assertThat(ErrorCode.NOT_FOUND.status()).isEqualTo(404);
        assertThat(ErrorCode.WARNINGS_NOT_ACKNOWLEDGED.status()).isEqualTo(409);
        assertThat(ErrorCode.REASON_REQUIRED.status()).isEqualTo(422);
        assertThat(ErrorCode.PERIOD_NOT_READY.status()).isEqualTo(422);
        assertThat(ErrorCode.LAST_USER_MANAGER.status()).isEqualTo(422);
        assertThat(ErrorCode.APP_VERSION_UNSUPPORTED.status()).isEqualTo(426);
        assertThat(ErrorCode.RATE_LIMITED.status()).isEqualTo(429);
        assertThat(ErrorCode.INTERNAL_ERROR.status()).isEqualTo(500);
        assertThat(ErrorCode.SERVICE_UNAVAILABLE.status()).isEqualTo(503);
        assertThat(ErrorCode.values()).hasSize(23);
    }
}
