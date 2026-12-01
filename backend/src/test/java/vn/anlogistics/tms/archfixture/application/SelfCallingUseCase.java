package vn.anlogistics.tms.archfixture.application;

import vn.anlogistics.tms.shared.security.AuthenticatedOnly;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** Lớp mẫu cho UseCaseRulesTest: tự gọi phương thức cần quyền, bỏ qua proxy. Không phải bean của ứng dụng. */
public class SelfCallingUseCase {
    @AuthenticatedOnly
    public void open() {
        restricted();
    }

    @RequiresPermission(Permission.USER_MANAGE)
    public void restricted() {}
}
