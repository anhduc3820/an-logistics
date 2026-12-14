package vn.anlogistics.tms.masterdata.infrastructure;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.domain.LatLng;

/** Chưa chọn nhà cung cấp: không gợi ý gì, điều phối đặt ghim tay (ADR-15). */
@Component
@ConditionalOnProperty(name = "tms.geocoding.provider", havingValue = "none", matchIfMissing = true)
class NoGeocodingProvider implements GeocodingProvider {

    @Override
    public List<AddressCandidate> search(String query, @Nullable LatLng near, @Nullable String sessionToken) {
        return List.of();
    }

    @Override
    public Optional<AddressCandidate> reverse(LatLng point) {
        return Optional.empty();
    }
}
