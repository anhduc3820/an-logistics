/** Xe, tài xế, giấy tờ và hạn, ngày nghỉ, nhắc hạn (MDM-02, MDM-03, FLM-01); identity chỉ đọc (Đ-14). Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "fleet",
        allowedDependencies = {"shared", "shared :: security", "shared :: events", "masterdata", "settings", "identity"
        })
@NullMarked
package vn.anlogistics.tms.fleet;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
