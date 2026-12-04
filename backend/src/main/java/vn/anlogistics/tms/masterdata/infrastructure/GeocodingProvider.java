package vn.anlogistics.tms.masterdata.infrastructure;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.masterdata.domain.LatLng;

/** Interface tìm địa chỉ sau máy chủ (tab 6 § Tìm địa chỉ, ADR-15). */
public interface GeocodingProvider {

    record AddressCandidate(String name, String addressText, double lat, double lng, String provider) {}

    List<AddressCandidate> search(String query, @Nullable LatLng near, @Nullable String sessionToken);

    Optional<AddressCandidate> reverse(LatLng point);
}
