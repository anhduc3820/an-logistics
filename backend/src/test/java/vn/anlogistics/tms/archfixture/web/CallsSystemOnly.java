package vn.anlogistics.tms.archfixture.web;

import vn.anlogistics.tms.archfixture.application.GoodUseCase;

/** Lớp mẫu cho UseCaseRulesTest: web gọi use case @SystemOnly. Không phải bean. */
public class CallsSystemOnly {

    public void handle(GoodUseCase useCase) {
        useCase.tick();
    }
}
