package vn.anlogistics.tms.shared.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Controller chỉ có trong kiểm thử để sinh từng loại lỗi. */
@RestController
@RequestMapping("/api/v1/test-errors")
class TestErrorController {

    private static final Logger log = LoggerFactory.getLogger(TestErrorController.class);

    record Payload(@NotBlank @Size(max = 10) String name) {}

    record Primitives(String name, boolean archived, Inner inner) {
        record Inner(int count) {}
    }

    @PostMapping("/primitives")
    Primitives primitives(@Valid @RequestBody Primitives payload) {
        return payload;
    }

    @GetMapping("/business")
    void business() {
        throw new BusinessRuleViolation(
                ErrorCode.VEHICLE_NOT_ELIGIBLE,
                List.of(new FieldViolation("vehicleId", "OVER_CAPACITY", "Tải vượt tải trọng")));
    }

    @GetMapping("/conflict")
    void conflict() {
        throw new ObjectOptimisticLockingFailureException(Object.class, "id");
    }

    @GetMapping("/denied")
    void denied() {
        throw new org.springframework.security.access.AccessDeniedException("no permission");
    }

    @GetMapping("/boom")
    void boom() {
        throw new IllegalStateException("secret internal detail");
    }

    @PostMapping("/validate")
    Payload validate(@Valid @RequestBody Payload payload) {
        return payload;
    }

    @GetMapping("/log-phone")
    void logPhone() {
        log.info("Login failed for +84901234567");
    }
}
