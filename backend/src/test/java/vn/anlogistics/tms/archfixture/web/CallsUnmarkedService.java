package vn.anlogistics.tms.archfixture.web;

import vn.anlogistics.tms.archfixture.application.PlainService;

/** Lớp mẫu cho UseCaseRulesTest: web gọi dịch vụ không đánh dấu. Không phải bean của ứng dụng. */
public class CallsUnmarkedService {
    public String handle(PlainService service) {
        return service.read();
    }
}
