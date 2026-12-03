package vn.anlogistics.tms.settings;

import java.util.UUID;

/** Giao diện công khai duy nhất của phân hệ settings cho phân hệ khác (tab 1 § Cấu trúc bên trong một phân hệ). */
public interface SettingsApi {

    /** Đọc giá trị tham số cài đặt của công ty (có cache Redis {@code settings}; chưa có trong DB trả mặc định). */
    <T> T get(UUID companyId, SettingKey<T> key);
}
