package vn.anlogistics.tms.archfixture.web;

import vn.anlogistics.tms.archfixture.application.GoodUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Lớp mẫu cho UseCaseRulesTest: khai một use case nhưng không gọi nó. Không phải bean. */
public class DeclaresWrongUseCase {

    @UseCaseEndpoint(GoodUseCase.class)
    public void handle() {}
}
