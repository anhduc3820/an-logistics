package vn.anlogistics.tms.notification.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.notification.application.GetTrackingPageUseCase;
import vn.anlogistics.tms.notification.application.ResolveTrackingPhotoUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Trang theo dõi đơn công khai {@code /t/{code}} (ngoài {@code /api}, có giới hạn gọi; TRK-04, Đ-47). */
@RestController
@RequestMapping("/t")
class TrackingPageController {

    private final GetTrackingPageUseCase page;
    private final ResolveTrackingPhotoUseCase photo;

    TrackingPageController(GetTrackingPageUseCase page, ResolveTrackingPhotoUseCase photo) {
        this.page = page;
        this.photo = photo;
    }

    @GetMapping("/{code}")
    @UseCaseEndpoint(GetTrackingPageUseCase.class)
    ResponseEntity<String> page(@PathVariable String code, HttpServletRequest request) {
        String html = page.handle(code, request.getRemoteAddr());
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8))
                .cacheControl(CacheControl.noStore())
                .header("X-Robots-Tag", "noindex, nofollow")
                .header("Referrer-Policy", "no-referrer")
                .header("X-Content-Type-Options", "nosniff")
                .header(
                        "Content-Security-Policy",
                        "default-src 'none'; style-src 'unsafe-inline'; img-src 'self'; base-uri 'none'; form-action 'none'")
                .body(html);
    }

    @GetMapping("/{code}/photos/{n}")
    @UseCaseEndpoint(ResolveTrackingPhotoUseCase.class)
    ResponseEntity<Void> photo(@PathVariable String code, @PathVariable int n, HttpServletRequest request) {
        String url = photo.handle(code, n, request.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .location(URI.create(url))
                .build();
    }
}
