package vn.anlogistics.tms.masterdata.application;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.domain.LatLng;
import vn.anlogistics.tms.masterdata.infrastructure.GeocodingProvider;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/** ORD-01 / MDM-06: tìm địa chỉ qua máy chủ ({@code GET /geocode?q=}, tối thiểu 3 ký tự, ADR-15). */
@Component
public class GeocodeSearchUseCase {

    public record CandidateView(String name, String addressText, double lat, double lng, String provider) {}

    private final GeocodingProvider provider;

    GeocodeSearchUseCase(GeocodingProvider provider) {
        this.provider = provider;
    }

    @RequiresPermission(Permission.ORDER_WRITE)
    public List<CandidateView> handle(
            @Nullable String query, @Nullable Double nearLat, @Nullable Double nearLng, @Nullable String sessionToken) {
        if (query == null || query.trim().length() < 3) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("q", "QUERY_TOO_SHORT", "Từ khoá tìm địa chỉ phải có ít nhất 3 ký tự")));
        }
        LatLng near = (nearLat != null && nearLng != null) ? new LatLng(nearLat, nearLng) : null;
        return provider.search(query.trim(), near, sessionToken).stream()
                .map(c -> new CandidateView(c.name(), c.addressText(), c.lat(), c.lng(), c.provider()))
                .toList();
    }
}
