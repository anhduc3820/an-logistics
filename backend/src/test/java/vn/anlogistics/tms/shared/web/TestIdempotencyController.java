package vn.anlogistics.tms.shared.web;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Controller chỉ có trong kiểm thử: "tạo mới" trả UUID mới, đếm số lần chạy thật. */
@RestController
@RequestMapping("/api/v1/test-idem")
class TestIdempotencyController {

    static final AtomicInteger CALLS = new AtomicInteger();

    record CreateRequest(String name) {}

    static final AtomicInteger FAILING_CALLS = new AtomicInteger();

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Object> create(@RequestBody CreateRequest request) {
        CALLS.incrementAndGet();
        return Map.of("id", UUID.randomUUID().toString(), "name", request.name());
    }

    /** Lần đầu lỗi 500, các lần sau thành công. */
    @PostMapping("/flaky")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Object> flaky(@RequestBody CreateRequest request) {
        if (FAILING_CALLS.getAndIncrement() == 0) {
            throw new IllegalStateException("first call fails");
        }
        return Map.of("id", UUID.randomUUID().toString(), "name", request.name());
    }
}
