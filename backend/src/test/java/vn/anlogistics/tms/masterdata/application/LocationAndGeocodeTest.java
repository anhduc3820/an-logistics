package vn.anlogistics.tms.masterdata.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.masterdata.domain.LatLng;
import vn.anlogistics.tms.masterdata.infrastructure.FakeGeocodingProvider;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

class LocationAndGeocodeTest {

    @Test
    void validatesLatLngAndGeofenceRadius() {
        var point = new LatLng(10.7640, 106.7915);
        assertThat(point.lat()).isEqualTo(10.7640);
        LatLng.validateGeofenceRadius(200);
        LatLng.validateGeofenceRadius(null);

        assertThatThrownBy(() -> new LatLng(91.0, 106.0))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> new LatLng(10.0, 200.0)).isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> LatLng.validateGeofenceRadius(10)).isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> LatLng.validateGeofenceRadius(3000)).isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void geocodeRequiresAtLeast3CharsAndReturnsFakeCandidates() {
        var useCase = new GeocodeSearchUseCase(new FakeGeocodingProvider());
        assertThatThrownBy(() -> useCase.handle("ab", null, null, null))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);

        var results = useCase.handle("Cát Lái", 10.76, 106.79, "tok-1");
        assertThat(results).isNotEmpty();
        assertThat(results.getFirst().name()).contains("Cát Lái");
    }
}
