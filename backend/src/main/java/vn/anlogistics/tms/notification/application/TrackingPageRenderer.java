package vn.anlogistics.tms.notification.application;

import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/** Dựng HTML trang theo dõi bằng Thymeleaf; mọi giá trị in bằng {@code th:text} nên được escape (Đ-47). */
@Component
class TrackingPageRenderer {

    private final TemplateEngine engine;

    TrackingPageRenderer() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("tracking/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        engine = new TemplateEngine();
        engine.setTemplateResolver(resolver);
    }

    String render(TrackingPageView view) {
        var variables = new Context();
        variables.setVariable("view", view);
        return engine.process("page", variables);
    }
}
