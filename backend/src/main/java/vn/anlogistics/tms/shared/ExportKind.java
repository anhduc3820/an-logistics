package vn.anlogistics.tms.shared;

import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.security.Permission;

/**
 * Loại việc xuất file (khớp CHECK của {@code shared.export_jobs.kind}). Quyền xuất tương ứng dùng khi người xem
 * không phải người tạo việc (Đ-29).
 */
public enum ExportKind {
    ORDERS_XLSX(Permission.ORDER_READ),
    STATEMENT_XLSX(Permission.STATEMENT_EXPORT),
    STATEMENT_PDF(Permission.STATEMENT_EXPORT),
    REPORT_XLSX(Permission.REPORT_EXPORT),
    DRIVER_DATA_ZIP(null);

    private final @Nullable Permission permission;

    ExportKind(@Nullable Permission permission) {
        this.permission = permission;
    }

    /** Quyền xuất tương ứng; {@code null} nghĩa là chỉ người tạo xem được. */
    public @Nullable Permission requiredPermission() {
        return permission;
    }
}
