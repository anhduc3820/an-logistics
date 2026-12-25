package vn.anlogistics.tms.notification.web;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.notification.application.IntegrationView;
import vn.anlogistics.tms.notification.application.ListIntegrationsUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Trạng thái các tích hợp ngoài cho người quản trị (ENG-505, tab 4 § Nền tảng). */
@RestController
@RequestMapping("/api/v1/integrations")
class IntegrationController {

    private final ListIntegrationsUseCase list;

    IntegrationController(ListIntegrationsUseCase list) {
        this.list = list;
    }

    @GetMapping
    @UseCaseEndpoint(ListIntegrationsUseCase.class)
    List<IntegrationView> list() {
        return list.handle();
    }
}
