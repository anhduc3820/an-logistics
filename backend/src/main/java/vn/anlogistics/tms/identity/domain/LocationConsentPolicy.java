package vn.anlogistics.tms.identity.domain;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Quy tắc phiên bản chính sách xử lý dữ liệu vị trí (PLT-06, BR-28, tab 7 § Dữ liệu cá nhân).
 * Văn bản dưới đây là bản nháp có số phiên bản cho tới khi khách hàng / tư vấn pháp lý cung cấp bản chính thức.
 */
public final class LocationConsentPolicy {

    public static final String CURRENT_VERSION = "1.0";
    public static final String DRAFT_SUMMARY_VI =
            "Bản nháp chính sách xử lý dữ liệu vị trí (phiên bản 1.0): hệ thống chỉ thu vị trí điện thoại trong ca "
                    + "làm việc để xác nhận thao tác tại điểm và hỗ trợ điều phối; lưu tối đa 12 tháng (24 tháng cho "
                    + "toạ độ tại thao tác giao nhận). Tài xế có thể rút đồng ý bất cứ lúc nào.";

    private LocationConsentPolicy() {}

    /**
     * Đồng ý chỉ còn hiệu lực khi chưa rút và khớp đúng phiên bản chính sách hiện hành; khi phiên bản chính sách tăng
     * thì coi như chưa đồng ý (BR-28).
     */
    public static boolean isEffectiveFor(
            @Nullable String grantedPolicyVersion, @Nullable Instant withdrawnAt, String currentPolicyVersion) {
        return withdrawnAt == null && grantedPolicyVersion != null && grantedPolicyVersion.equals(currentPolicyVersion);
    }
}
