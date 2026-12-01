package vn.anlogistics.tms.archfixture.application;

import vn.anlogistics.tms.shared.security.AuthenticatedOnly;

/** Lớp mẫu cho UseCaseRulesTest: đánh dấu trên phương thức proxy không chặn được. Không phải bean. */
public class PrivateMarkedUseCase {

    public void entry() {
        hidden();
    }

    @AuthenticatedOnly
    private void hidden() {}
}
