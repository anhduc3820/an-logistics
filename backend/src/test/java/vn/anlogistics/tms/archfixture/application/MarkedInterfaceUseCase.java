package vn.anlogistics.tms.archfixture.application;

import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** Lớp mẫu cho UseCaseRulesTest: đánh dấu trên interface không có tác dụng. Không phải bean của ứng dụng. */
public interface MarkedInterfaceUseCase {
    @AuthenticatedOnly
    void handle();
}
