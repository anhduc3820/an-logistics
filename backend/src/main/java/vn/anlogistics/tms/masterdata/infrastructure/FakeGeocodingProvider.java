package vn.anlogistics.tms.masterdata.infrastructure;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.domain.LatLng;

/**
 * Bản giả lập tìm địa chỉ cho kiểm thử và chạy cục bộ (ADR-15, tab 6); prod cấm.
 * Kết quả đệm trong Redis cache {@code geocode}.
 */
@Component
@ConditionalOnProperty(name = "tms.geocoding.provider", havingValue = "fake")
public class FakeGeocodingProvider implements GeocodingProvider {

    private static final List<AddressCandidate> CATALOG = List.of(
            new AddressCandidate("Cảng Cát Lái", "Nguyễn Thị Định, TP. Thủ Đức, TP.HCM", 10.7640, 106.7915, "FAKE"),
            new AddressCandidate("KCN VSIP 1", "Đại lộ Hữu Nghị, Thuận An, Bình Dương", 10.9167, 106.7318, "FAKE"),
            new AddressCandidate("KCN Tân Bình", "Tây Thạnh, Tân Phú, TP.HCM", 10.8169, 106.6258, "FAKE"),
            new AddressCandidate("KCN Sóng Thần 1", "Dĩ An, Bình Dương", 10.8962, 106.7501, "FAKE"),
            new AddressCandidate("KCN Hiệp Phước", "Nhà Bè, TP.HCM", 10.6317, 106.7510, "FAKE"),
            new AddressCandidate("KCN Amata", "Long Bình, Biên Hoà, Đồng Nai", 10.9456, 106.8768, "FAKE"));

    @Override
    @Cacheable(
            cacheNames = "geocode",
            key = "T(vn.anlogistics.tms.shared.CacheKeys).global(#query.trim().toLowerCase())",
            unless = "#result == null || #result.isEmpty()")
    public List<AddressCandidate> search(String query, @Nullable LatLng near, @Nullable String sessionToken) {
        var needle = query.trim().toLowerCase(Locale.ROOT);
        var matched = CATALOG.stream()
                .filter(c -> c.name().toLowerCase(Locale.ROOT).contains(needle)
                        || c.addressText().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
        return matched.isEmpty() ? List.of(CATALOG.getFirst()) : matched;
    }

    @Override
    public Optional<AddressCandidate> reverse(LatLng point) {
        return Optional.of(new AddressCandidate(
                "Vị trí đã ghim",
                String.format(Locale.ROOT, "%.5f, %.5f", point.lat(), point.lng()),
                point.lat(),
                point.lng(),
                "FAKE"));
    }
}
