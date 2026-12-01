/** Trạng thái chứng từ gốc theo đơn (DOC-01). Chiều gọi trực tiếp theo tab 1 (docs/01-kien-truc.md § Danh sách phân hệ). */
@ApplicationModule(
        displayName = "documents",
        allowedDependencies = {"shared", "shared :: security", "shared :: events", "order", "settings"})
@NullMarked
package vn.anlogistics.tms.documents;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
