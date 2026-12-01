package vn.anlogistics.tms.archfixture.application;

import org.springframework.boot.test.context.TestComponent;

/** Lớp mẫu cho UseCaseRulesTest: dịch vụ đọc không đánh dấu. Không phải bean của ứng dụng. */
@TestComponent
public class PlainService {
    public String read() {
        return "secret";
    }
}
