package vn.anlogistics.tms.archfixture.application;

import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** Lớp mẫu cho UseCaseRulesTest: lớp final không tạo proxy được. Không phải bean của ứng dụng. */
public final class FinalClassUseCase {
    @AuthenticatedOnly
    public void handle() {}
}
