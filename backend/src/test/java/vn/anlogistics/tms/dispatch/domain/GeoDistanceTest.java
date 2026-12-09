package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class GeoDistanceTest {

    // Kho Thủ Đức: 10.8490, 106.7710
    private static final double STOP_LAT = 10.8490;
    private static final double STOP_LON = 106.7710;

    @Test
    void computesHaversineDistanceInMeters() {
        // Dịch ~111 m về hướng Bắc (~0.001 độ vĩ)
        double meters = GeoDistance.distanceMeters(STOP_LAT, STOP_LON, STOP_LAT + 0.001, STOP_LON);
        assertThat(meters).isCloseTo(111.2, within(1.5));
    }

    @Test
    void BR10_noFlagInsideLocationRadius() {
        // Cách ~111 m, bán kính riêng của địa điểm = 150 m -> trong vùng
        boolean mismatch = GeoDistance.isGeofenceMismatch(STOP_LAT, STOP_LON, 150, 200, STOP_LAT + 0.001, STOP_LON);
        assertThat(mismatch).isFalse();
    }

    @Test
    void BR10_flagsOutsideGeofence() {
        // Cách ~111 m, bán kính riêng của địa điểm = 80 m -> ngoài vùng
        boolean mismatch = GeoDistance.isGeofenceMismatch(STOP_LAT, STOP_LON, 80, 200, STOP_LAT + 0.001, STOP_LON);
        assertThat(mismatch).isTrue();
    }

    @Test
    void BR10_usesDefaultRadiusWhenLocationHasNone() {
        // Địa điểm không có bán kính riêng -> dùng geofence.default_radius_m = 200 m
        assertThat(GeoDistance.isGeofenceMismatch(STOP_LAT, STOP_LON, null, 200, STOP_LAT + 0.001, STOP_LON))
                .isFalse();
        // Dịch ~333 m (> 200 m) -> gắn cờ geofence_mismatch
        assertThat(GeoDistance.isGeofenceMismatch(STOP_LAT, STOP_LON, null, 200, STOP_LAT + 0.003, STOP_LON))
                .isTrue();
    }

    @Test
    void BR10_recordsWithoutCoordinates() {
        // Không có toạ độ điện thoại -> vẫn ghi sự kiện kèm cờ geofence_mismatch
        assertThat(GeoDistance.isGeofenceMismatch(STOP_LAT, STOP_LON, 200, 200, null, null))
                .isTrue();
        // Điểm nhập tay không có toạ độ cổng -> gắn cờ geofence_mismatch
        assertThat(GeoDistance.isGeofenceMismatch(null, null, null, 200, STOP_LAT, STOP_LON))
                .isTrue();
    }
}
