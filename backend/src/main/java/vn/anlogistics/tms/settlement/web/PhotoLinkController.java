package vn.anlogistics.tms.settlement.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.settlement.application.ResolvePhotoLinkUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Ảnh trong bảng kê: {@code /p/{code}} (ngoài {@code /api}, công khai, có giới hạn gọi; RPT-01, Đ-25). */
@RestController
@RequestMapping("/p")
class PhotoLinkController {

    private final ResolvePhotoLinkUseCase resolve;

    PhotoLinkController(ResolvePhotoLinkUseCase resolve) {
        this.resolve = resolve;
    }

    @GetMapping("/{code}")
    @UseCaseEndpoint(ResolvePhotoLinkUseCase.class)
    ResponseEntity<Void> redirect(@PathVariable String code, HttpServletRequest request) {
        String url = resolve.handle(code, request.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .location(URI.create(url))
                .build();
    }
}
