/** Thông báo đẩy, danh sách thông báo trong ứng dụng (PLT-03), trang theo dõi đơn và thông báo cho khách (TRK-04, PLT-07). Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "notification",
        allowedDependencies = {"shared", "shared :: security", "shared :: events", "identity", "tracking", "settings"})
@NullMarked
package vn.anlogistics.tms.notification;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
