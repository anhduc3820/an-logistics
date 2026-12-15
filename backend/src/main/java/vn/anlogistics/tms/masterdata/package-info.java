/** Loại xe, khách hàng, bên gửi/nhận, hợp đồng, địa điểm, nhà xe thuê ngoài (MDM-01, MDM-04–MDM-07). Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "masterdata",
        allowedDependencies = {"shared", "shared :: security", "shared :: events", "settings"})
@NullMarked
package vn.anlogistics.tms.masterdata;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
