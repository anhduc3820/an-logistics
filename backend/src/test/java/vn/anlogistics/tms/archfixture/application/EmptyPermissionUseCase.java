package vn.anlogistics.tms.archfixture.application;

import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Lớp mẫu cho UseCaseRulesTest: @RequiresPermission trống. Không phải bean. */
public class EmptyPermissionUseCase {

    @RequiresPermission
    public void handle() {}
}
