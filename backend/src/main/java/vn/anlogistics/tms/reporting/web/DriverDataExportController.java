package vn.anlogistics.tms.reporting.web;

import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.reporting.application.ExportDriverDataUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Xuất dữ liệu cá nhân của một tài xế (tab 7 § Dữ liệu cá nhân; tab 4 § Xuất file). */
@RestController
@RequestMapping("/api/v1/drivers")
class DriverDataExportController {

    private final ExportDriverDataUseCase export;

    DriverDataExportController(ExportDriverDataUseCase export) {
        this.export = export;
    }

    @PostMapping("/{id}/data-export")
    @UseCaseEndpoint(ExportDriverDataUseCase.class)
    ExportDriverDataUseCase.DriverDataExportJob exportDriverData(@PathVariable UUID id) {
        return export.handle(id);
    }
}
