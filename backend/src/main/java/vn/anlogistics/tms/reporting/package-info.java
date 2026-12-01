/** Báo cáo vận hành và chỉ số, chỉ đọc qua view (RPT-03). Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "reporting",
        allowedDependencies = {"shared", "shared :: security", "shared :: events", "settings"})
@NullMarked
package vn.anlogistics.tms.reporting;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
