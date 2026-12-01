package vn.anlogistics.tms.archfixture.application;

import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** Lớp mẫu cho UseCaseRulesTest: đánh dấu trên phương thức final. Không phải bean của ứng dụng. */
public class FinalMarkedUseCase {
    @AuthenticatedOnly
    public final void handle() {}
}
