/** Nhật ký thao tác chỉ ghi thêm (PLT-04). Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "audit",
        allowedDependencies = {"shared", "shared :: security", "settings"})
@NullMarked
package vn.anlogistics.tms.audit;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
