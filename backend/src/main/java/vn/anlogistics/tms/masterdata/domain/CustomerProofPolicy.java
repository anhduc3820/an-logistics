package vn.anlogistics.tms.masterdata.domain;

import java.util.ArrayList;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Giá trị mặc định và kiểm tra yêu cầu bằng chứng của khách hàng (MDM-04, BR-12, Đ-14). */
public final class CustomerProofPolicy {

    public static final short DEFAULT_PICKUP_MIN_PHOTOS = 0;
    public static final short DEFAULT_DELIVERY_MIN_PHOTOS = 1;
    public static final boolean DEFAULT_RECIPIENT_NAME_REQUIRED = true;

    private CustomerProofPolicy() {}

    public static void validate(short pickupMinPhotos, short deliveryMinPhotos, @Nullable Short photoRetentionMonths) {
        var violations = new ArrayList<FieldViolation>();
        if (pickupMinPhotos < 0 || pickupMinPhotos > 20) {
            violations.add(new FieldViolation(
                    "pickupMinPhotos", "OUT_OF_RANGE", "Số ảnh tối thiểu khi lấy hàng phải trong khoảng 0..20"));
        }
        if (deliveryMinPhotos < 0 || deliveryMinPhotos > 20) {
            violations.add(new FieldViolation(
                    "deliveryMinPhotos", "OUT_OF_RANGE", "Số ảnh tối thiểu khi giao hàng phải trong khoảng 0..20"));
        }
        if (photoRetentionMonths != null && (photoRetentionMonths < 1 || photoRetentionMonths > 120)) {
            violations.add(new FieldViolation(
                    "photoRetentionMonths", "OUT_OF_RANGE", "Thời hạn lưu ảnh phải trong khoảng 1..120 tháng"));
        }
        if (!violations.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, violations);
        }
    }
}
