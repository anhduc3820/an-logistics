package vn.anlogistics.tms.archfixture.application;

import vn.anlogistics.tms.shared.security.AuthenticatedOnly;
import vn.anlogistics.tms.shared.security.SystemOnly;

/** Lớp mẫu cho UseCaseRulesTest: có hai đánh dấu. Không phải bean. */
public class TwoMarkersUseCase {

    @AuthenticatedOnly
    @SystemOnly
    public void handle() {}
}
