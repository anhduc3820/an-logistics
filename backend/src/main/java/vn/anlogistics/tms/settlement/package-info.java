/** Kỳ đối soát, bảng kê, chốt kỳ có phiên bản, đường dẫn ảnh /p/ (RPT-01, RPT-02). Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "settlement",
        allowedDependencies = {"shared", "shared :: security", "shared :: events", "masterdata", "settings"})
@NullMarked
package vn.anlogistics.tms.settlement;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
