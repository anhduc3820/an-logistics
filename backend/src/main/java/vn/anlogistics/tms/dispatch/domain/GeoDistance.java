package vn.anlogistics.tms.dispatch.domain;

import org.jspecify.annotations.Nullable;

/**
 * Khoảng cách mặt cầu Haversine thuần Java cho kiểm tra vùng địa lý khi tài xế báo {@code STOP_ARRIVED} (BR-10, báo
 * cáo công nghệ § 4.5 DRV-04).
 */
public final class GeoDistance {

    private static final double EARTH_RADIUS_M = 6_371_000.0;

    private GeoDistance() {}

    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);
        double sinLat = Math.sin(dLat / 2.0);
        double sinLon = Math.sin(dLon / 2.0);
        double a = sinLat * sinLat + Math.cos(rLat1) * Math.cos(rLat2) * sinLon * sinLon;
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1.0 - a)));
        return EARTH_RADIUS_M * c;
    }

    /**
     * BR-10: so với bán kính riêng của địa điểm, không có thì dùng {@code defaultRadiusM}. Ngoài vùng hoặc thiếu toạ độ
     * thì vẫn ghi sự kiện và gắn cờ {@code geofence_mismatch}.
     */
    public static boolean isGeofenceMismatch(
            @Nullable Double stopLat,
            @Nullable Double stopLon,
            @Nullable Integer stopRadiusM,
            int defaultRadiusM,
            @Nullable Double eventLat,
            @Nullable Double eventLon) {
        if (stopLat == null || stopLon == null || eventLat == null || eventLon == null) {
            return true;
        }
        int radius = stopRadiusM != null ? stopRadiusM : defaultRadiusM;
        return distanceMeters(stopLat, stopLon, eventLat, eventLon) > radius;
    }
}
