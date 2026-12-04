package vn.anlogistics.tms.masterdata.domain;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Toạ độ WGS84 (WGS84 / SRID 4326) và quy tắc kiểm tra bán kính địa điểm (MDM-06, Đ-14). */
public record LatLng(double lat, double lng) {

    public LatLng {
        var violations = new ArrayList<FieldViolation>();
        if (lat < -90.0 || lat > 90.0 || Double.isNaN(lat)) {
            violations.add(new FieldViolation("lat", "INVALID_LAT", "Vĩ độ phải nằm trong khoảng -90..90"));
        }
        if (lng < -180.0 || lng > 180.0 || Double.isNaN(lng)) {
            violations.add(new FieldViolation("lng", "INVALID_LNG", "Kinh độ phải nằm trong khoảng -180..180"));
        }
        if (!violations.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, violations);
        }
    }

    public static void validateGeofenceRadius(@Nullable Integer radiusM) {
        if (radiusM != null && (radiusM < 20 || radiusM > 2000)) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "geofenceRadiusM", "OUT_OF_RANGE", "Bán kính vùng địa lý phải trong khoảng 20..2000 m")));
        }
    }
}
