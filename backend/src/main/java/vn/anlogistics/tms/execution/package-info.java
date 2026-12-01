/** Sự kiện tài xế, ca, mốc giờ, bằng chứng, ngoại lệ, đồng bộ, dữ kiện phát sinh (DSP-06, DRV-01, DRV-02, DRV-04–DRV-09). Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "execution",
        allowedDependencies = {"shared", "shared :: security", "shared :: events", "dispatch", "settings"})
@NullMarked
package vn.anlogistics.tms.execution;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
