package vn.anlogistics.tms.archfixture.web;

import vn.anlogistics.tms.archfixture.application.GoodUseCase;

/** Lớp mẫu cho UseCaseRulesTest: web gọi use case có đánh dấu. Không phải bean của ứng dụng. */
public class CallsMarkedUseCase {
    public void handle(GoodUseCase useCase) {
        useCase.handle();
    }
}
