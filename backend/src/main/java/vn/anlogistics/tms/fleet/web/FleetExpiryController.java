package vn.anlogistics.tms.fleet.web;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.fleet.application.ListExpiringDocumentsUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Giấy tờ sắp hết hạn (FLM-01). */
@RestController
@RequestMapping("/api/v1/fleet")
class FleetExpiryController {

    private final ListExpiringDocumentsUseCase listExpiring;

    FleetExpiryController(ListExpiringDocumentsUseCase listExpiring) {
        this.listExpiring = listExpiring;
    }

    @GetMapping("/expiring-documents")
    @UseCaseEndpoint(ListExpiringDocumentsUseCase.class)
    List<ListExpiringDocumentsUseCase.ExpiringDocumentView> expiringDocuments() {
        return listExpiring.handle();
    }
}
