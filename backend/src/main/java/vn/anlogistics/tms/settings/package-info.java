/** Tham số vận hành, danh mục lý do (PLT-05). Mọi phân hệ được gọi để đọc. Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "settings",
        allowedDependencies = {"shared", "shared :: security"})
@NullMarked
package vn.anlogistics.tms.settings;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
