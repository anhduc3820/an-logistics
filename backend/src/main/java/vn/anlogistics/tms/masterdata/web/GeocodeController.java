package vn.anlogistics.tms.masterdata.web;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.masterdata.application.GeocodeSearchUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** ORD-01 / MDM-06: tìm địa chỉ qua máy chủ (ADR-15, tab 4). */
@RestController
@RequestMapping("/api/v1/geocode")
class GeocodeController {

    private final GeocodeSearchUseCase searchUseCase;

    GeocodeController(GeocodeSearchUseCase searchUseCase) {
        this.searchUseCase = searchUseCase;
    }

    @GetMapping
    @UseCaseEndpoint(GeocodeSearchUseCase.class)
    List<GeocodeSearchUseCase.CandidateView> search(
            @RequestParam(name = "q", required = false) @Nullable String query,
            @RequestParam(required = false) @Nullable Double nearLat,
            @RequestParam(required = false) @Nullable Double nearLng,
            @RequestParam(required = false) @Nullable String sessionToken) {
        return searchUseCase.handle(query, nearLat, nearLng, sessionToken);
    }
}
