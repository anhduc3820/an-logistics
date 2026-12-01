package vn.anlogistics.tms.archfixture.application;

import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** Lớp mẫu cho UseCaseRulesTest: đánh dấu trên phương thức static. Không phải bean của ứng dụng. */
public class StaticMarkedUseCase {
    @AuthenticatedOnly
    public static void handle() {}
}
