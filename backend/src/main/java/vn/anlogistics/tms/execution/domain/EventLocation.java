package vn.anlogistics.tms.execution.domain;

import org.jspecify.annotations.Nullable;

/** Toạ độ kèm độ chính xác (mét) gửi cùng sự kiện tài xế. */
public record EventLocation(
        double lat, double lon, @Nullable Integer accuracyM) {

    public boolean isValid() {
        return !Double.isNaN(lat)
                && !Double.isNaN(lon)
                && lat >= -90.0
                && lat <= 90.0
                && lon >= -180.0
                && lon <= 180.0
                && (accuracyM == null || accuracyM >= 0);
    }
}
