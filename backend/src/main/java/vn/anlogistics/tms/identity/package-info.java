/** Tài khoản, đăng nhập, phiên, vai trò và quyền (Casbin), đồng ý (PLT-01, PLT-02, PLT-06). Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "identity",
        allowedDependencies = {"shared", "shared :: security", "shared :: events", "settings"})
@NullMarked
package vn.anlogistics.tms.identity;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
