package vn.anlogistics.tms.shared.web;

import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.shared.application.GetExportJobUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** {@code GET /api/v1/exports/{id}}: trạng thái việc xuất file (ORD-05, RPT-01, RPT-03; Đ-26). */
@RestController
@RequestMapping("/api/v1/exports")
class ExportController {

    private final GetExportJobUseCase getExportJob;

    ExportController(GetExportJobUseCase getExportJob) {
        this.getExportJob = getExportJob;
    }

    @GetMapping("/{id}")
    @UseCaseEndpoint(GetExportJobUseCase.class)
    GetExportJobUseCase.ExportJobView get(@PathVariable UUID id) {
        return getExportJob.handle(id);
    }
}
