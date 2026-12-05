package vn.anlogistics.tms.settings;

import java.util.List;
import java.util.UUID;

/** Giao diện công khai duy nhất của phân hệ settings cho phân hệ khác (tab 1 § Cấu trúc bên trong một phân hệ). */
public interface SettingsApi {

    /** Tóm tắt một lý do đang hoạt động cho các phân hệ khác (vd. {@code /driver/bootstrap}). */
    record ReasonCodeSummary(
            UUID id,
            String groupCode,
            String code,
            String label,
            boolean requiresPhoto,
            boolean requiresNote,
            int sortOrder) {}

    /** Đọc giá trị tham số cài đặt của công ty (có cache Redis {@code settings}; chưa có trong DB trả mặc định). */
    <T> T get(UUID companyId, SettingKey<T> key);

    /** Đọc danh mục lý do đang hoạt động của công ty (chưa lưu trữ, có cache Redis {@code reason-codes}). */
    List<ReasonCodeSummary> listActiveReasonCodes(UUID companyId);
}
