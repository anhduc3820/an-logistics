package vn.anlogistics.tms.dispatch.application;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import vn.anlogistics.tms.dispatch.domain.TripStatus;
import vn.anlogistics.tms.dispatch.infrastructure.TripStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.PdfRenderer;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.RequiresPermission;

/**
 * DSP-01: {@code GET /trips/{id}/waybill.pdf} (Đ-18). Chuyến nháp và đã huỷ vẫn in được nhưng có dòng cảnh báo (Đ-44).
 * Dữ liệu ghép cùng cách với app tài xế; giá trị chỉ vào HTML qua {@code th:text} nên được thoát ký tự.
 */
@Component
public class PrintWaybillUseCase {

    public record WaybillPdf(String filename, byte[] content) {}

    private final CompanyContext context;
    private final TripStore store;
    private final DriverTripAssembler assembler;
    private final PdfRenderer renderer;
    private final TemplateEngine engine;

    PrintWaybillUseCase(CompanyContext context, TripStore store, DriverTripAssembler assembler, PdfRenderer renderer) {
        this.context = context;
        this.store = store;
        this.assembler = assembler;
        this.renderer = renderer;
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("waybill/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        engine = new TemplateEngine();
        engine.setTemplateResolver(resolver);
    }

    @RequiresPermission(Permission.TRIP_READ)
    @Transactional(readOnly = true)
    public WaybillPdf handle(UUID tripId) {
        var companyId = context.requireCompanyId();
        var trip = store.findById(companyId, tripId).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.NOT_FOUND));
        var document = WaybillDocument.from(
                assembler.assemble(companyId, List.of(trip)).getFirst());
        var variables = new Context();
        variables.setVariable("document", document);
        variables.setVariable("banner", banner(trip.status()));
        byte[] content = renderer.render(engine.process("waybill", variables));
        return new WaybillPdf(trip.code() + "-v" + document.version() + ".pdf", content);
    }

    private static @Nullable String banner(TripStatus status) {
        return switch (status) {
            case DRAFT -> "BẢN NHÁP";
            case CANCELLED -> "CHUYẾN ĐÃ HUỶ";
            default -> null;
        };
    }
}
