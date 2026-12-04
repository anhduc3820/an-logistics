package vn.anlogistics.tms.identity.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.identity.application.GetDriverConsentUseCase;
import vn.anlogistics.tms.identity.application.RecordDriverConsentUseCase;
import vn.anlogistics.tms.identity.domain.ConsentAction;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** PLT-06: đồng ý hoặc rút đồng ý xử lý dữ liệu vị trí của tài xế (tab 4 § Dành cho tài xế, BR-28). */
@RestController
@RequestMapping("/api/v1/driver/consents")
class DriverConsentController {

    private final GetDriverConsentUseCase getConsent;
    private final RecordDriverConsentUseCase recordConsent;

    DriverConsentController(GetDriverConsentUseCase getConsent, RecordDriverConsentUseCase recordConsent) {
        this.getConsent = getConsent;
        this.recordConsent = recordConsent;
    }

    record ConsentRequest(
            @NotNull ConsentAction action,
            @Nullable @Size(max = 30) String policyVersion,
            @Nullable UUID deviceId) {}

    @GetMapping
    @UseCaseEndpoint(GetDriverConsentUseCase.class)
    RecordDriverConsentUseCase.ConsentStatus current() {
        return getConsent.handle();
    }

    @PostMapping
    @UseCaseEndpoint(RecordDriverConsentUseCase.class)
    RecordDriverConsentUseCase.ConsentStatus record(@Valid @RequestBody ConsentRequest body) {
        return recordConsent.handle(
                new RecordDriverConsentUseCase.Command(body.action(), body.policyVersion(), body.deviceId()));
    }
}
