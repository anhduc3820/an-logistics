/** Chuyến, điểm dừng, gán xe, việc cần xử lý, sửa số liệu, leo thang SOS (DSP-01–DSP-05). Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "dispatch",
        allowedDependencies = {
            "shared",
            "shared :: security",
            "shared :: events",
            "order",
            "fleet",
            "masterdata",
            "settings"
        })
@NullMarked
package vn.anlogistics.tms.dispatch;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
