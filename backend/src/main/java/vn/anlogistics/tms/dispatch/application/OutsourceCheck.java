package vn.anlogistics.tms.dispatch.application;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.domain.TripKind;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Thông tin thuê ngoài đi đúng với loại chuyến (DSP-05): nhà xe còn dùng, biển số và tên tài xế bắt buộc. */
@Component
class OutsourceCheck {

    private final MasterdataApi masterdata;

    OutsourceCheck(MasterdataApi masterdata) {
        this.masterdata = masterdata;
    }

    /** @return {@code null} với chuyến xe công ty */
    TripStore.@Nullable Carrier require(UUID companyId, TripKind kind, TripViews.@Nullable Outsource input) {
        if (kind == TripKind.OWN) {
            if (input != null) {
                throw invalid(List.of(violation("outsource", "NOT_OUTSOURCED", "Chuyến xe công ty không có nhà xe")));
            }
            return null;
        }
        if (input == null) {
            throw invalid(List.of(violation("outsource", "OUTSOURCE_REQUIRED", "Chuyến thuê ngoài phải có nhà xe")));
        }
        var violations = new ArrayList<FieldViolation>();
        if (!masterdata.carrierExists(companyId, input.carrierId())) {
            violations.add(violation("outsource.carrierId", "CARRIER_NOT_FOUND", "Không tìm thấy nhà xe"));
        }
        String plate = text(violations, "outsource.carrierPlate", input.carrierPlate(), 20, "biển số");
        String driverName = text(violations, "outsource.driverName", input.driverName(), 200, "tên tài xế");
        String phone = input.driverPhone() == null || input.driverPhone().isBlank()
                ? null
                : text(violations, "outsource.driverPhone", input.driverPhone(), 20, "số điện thoại");
        if (!violations.isEmpty()) {
            throw invalid(violations);
        }
        return new TripStore.Carrier(input.carrierId(), plate, driverName, phone);
    }

    private static String text(
            List<FieldViolation> violations, String field, @Nullable String raw, int max, String label) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty() || value.length() > max) {
            violations.add(violation(field, "INVALID_VALUE", "Cần nhập " + label + ", tối đa " + max + " ký tự"));
        }
        return value;
    }

    private static FieldViolation violation(String field, String code, String message) {
        return new FieldViolation(field, code, message);
    }

    private static BusinessRuleViolation invalid(List<FieldViolation> violations) {
        return new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, violations);
    }
}
