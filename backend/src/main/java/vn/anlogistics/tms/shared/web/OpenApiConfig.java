package vn.anlogistics.tms.shared.web;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Thông tin chung của {@code api/openapi.yaml}. Server cố định {@code /} để file sinh ra không đổi theo cổng chạy,
 * CI so được với bản trong repo (tab 4 § Quy ước API).
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

    @Bean
    OpenAPI tmsOpenApi() {
        return new OpenAPI()
                .info(new Info().title("TMS An Logistics API").version("v1"))
                .servers(List.of(new Server().url("/")));
    }
}
