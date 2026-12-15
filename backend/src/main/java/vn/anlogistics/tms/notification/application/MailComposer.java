package vn.anlogistics.tms.notification.application;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import vn.anlogistics.tms.notification.domain.MessageKind;

/** Dựng thư tiếng Việt cho khách (PLT-07): HTML từ mẫu Thymeleaf, kèm bản chữ thuần. Không có tên người nhận hàng. */
@Component
class MailComposer {

    private final TemplateEngine engine;

    MailComposer() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("mail/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        engine = new TemplateEngine();
        engine.setTemplateResolver(resolver);
    }

    /**
     * @param orderCode mã đơn; trống với {@code STATEMENT_READY}
     * @param link đường dẫn theo dõi đơn; trống với {@code STATEMENT_READY}
     */
    OutboundMessageSender.Message compose(
            MessageKind kind, String recipient, @Nullable String orderCode, @Nullable String link) {
        String subject;
        String heading;
        String paragraph;
        switch (kind) {
            case PICKED_UP -> {
                subject = "An Logistics: đơn " + orderCode + " đã được lấy hàng";
                heading = "Đơn " + orderCode + " đã được lấy hàng";
                paragraph = "Xe của An Logistics đã lấy hàng của đơn " + orderCode + " và đang trên đường giao.";
            }
            case DELIVERED -> {
                subject = "An Logistics: đơn " + orderCode + " đã giao";
                heading = "Đơn " + orderCode + " đã giao";
                paragraph = "Đơn " + orderCode + " đã được giao. Quý khách có thể xem giờ giao và ảnh giao hàng.";
            }
            case DELIVERY_FAILED -> {
                subject = "An Logistics: đơn " + orderCode + " giao không thành công";
                heading = "Đơn " + orderCode + " giao không thành công";
                paragraph = "Đơn " + orderCode + " chưa giao được. Bộ phận điều phối sẽ liên hệ để sắp xếp lại.";
            }
            case STATEMENT_READY -> {
                subject = "An Logistics: bảng kê đã sẵn sàng";
                heading = "Bảng kê đã sẵn sàng";
                paragraph =
                        "Bảng kê của kỳ vừa chốt đã sẵn sàng. Vui lòng liên hệ An Logistics Vina để nhận bản chính thức.";
            }
            default -> throw new IllegalArgumentException(kind.name());
        }
        String linkLabel = "Xem tình trạng đơn hàng";
        var variables = new Context();
        variables.setVariable("subject", subject);
        variables.setVariable("heading", heading);
        variables.setVariable("paragraph", paragraph);
        variables.setVariable("link", link);
        variables.setVariable("linkLabel", linkLabel);
        String html = engine.process("message", variables);
        String text = heading + "\n\n" + paragraph + (link == null ? "" : "\n\n" + linkLabel + ": " + link)
                + "\n\nAn Logistics Vina\nThư tự động, vui lòng không trả lời thư này.";
        return new OutboundMessageSender.Message(recipient, subject, html, text);
    }
}
