/** Điểm vị trí, bản đồ đội xe, thiết bị giám sát hành trình, quãng đường chuyến (TRK-01, TRK-02). Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "tracking",
        allowedDependencies = {"shared", "shared :: security", "shared :: events", "fleet", "settings"})
@NullMarked
package vn.anlogistics.tms.tracking;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
