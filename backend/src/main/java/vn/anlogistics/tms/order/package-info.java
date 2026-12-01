/** Đơn, điểm lấy/giao, dòng hàng, tách, huỷ, hẹn lại (ORD-01–ORD-05). Schema ordering. Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "order",
        allowedDependencies = {"shared", "shared :: security", "shared :: events", "masterdata", "settings"})
@NullMarked
package vn.anlogistics.tms.order;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
