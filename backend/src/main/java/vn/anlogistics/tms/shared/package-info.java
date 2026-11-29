/** Kiểu dùng chung: ID, thời gian, lỗi, ngữ cảnh công ty, lưu file, đánh dấu quyền; shared không gọi phân hệ nào (tab 1). */
@ApplicationModule(
        displayName = "shared",
        allowedDependencies = {})
@NullMarked
package vn.anlogistics.tms.shared;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
