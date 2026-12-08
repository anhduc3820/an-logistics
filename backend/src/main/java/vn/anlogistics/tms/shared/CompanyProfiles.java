package vn.anlogistics.tms.shared;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Thông tin đơn vị kinh doanh vận tải in trên giấy vận tải (Đ-18). Các trường ngoài tên được phép trống. */
public interface CompanyProfiles {

    Profile get(UUID companyId);

    record Profile(
            String name,
            @Nullable String transportLicenseNo,
            @Nullable String addressText,
            @Nullable String phone) {}
}
