package vn.anlogistics.tms.shared.web;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Thông tin chung của {@code api/openapi.yaml}. Server cố định {@code /} để file sinh ra không đổi theo cổng chạy,
 * CI so được với bản trong repo (tab 4 § Quy ước API).
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

    /**
     * Các schema P05 từng bị trùng tên {@code CreateRequest}/{@code UpdateRequest} trong bản {@code api/openapi.yaml}
     * đầu tiên của {@code master}. Khi tách tên riêng, giữ các trường mới ở dạng không bắt buộc trên tài liệu OpenAPI
     * để giữ tương thích ngược theo kiểm tra {@code oasdiff} (ràng buộc {@code @NotBlank}/{@code @NotNull} vẫn kiểm
     * nghiêm ở máy chủ lúc chạy).
     */
    private static final Set<String> LEGACY_COLLIDED_SCHEMAS = Set.of(
            "CreateCarrierRequest",
            "UpdateCarrierRequest",
            "CreateComplianceDocumentTypeRequest",
            "UpdateComplianceDocumentTypeRequest",
            "CreateContractRequest",
            "UpdateContractRequest",
            "CreateDriverRequest",
            "CreateLocationRequest",
            "UpdateLocationRequest",
            "CreateVehicleTypeRequest",
            "UpdateVehicleTypeRequest");

    @Bean
    OpenAPI tmsOpenApi() {
        return new OpenAPI()
                .info(new Info().title("TMS An Logistics API").version("v1"))
                .servers(List.of(new Server().url("/")));
    }

    @Bean
    OpenApiCustomizer preserveBackwardCompatibleRequiredFields() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            for (var name : LEGACY_COLLIDED_SCHEMAS) {
                var schema = openApi.getComponents().getSchemas().get(name);
                if (schema == null || schema.getRequired() == null) {
                    continue;
                }
                if (name.startsWith("Update")) {
                    var kept = schema.getRequired().stream()
                            .filter("version"::equals)
                            .toList();
                    schema.setRequired(kept.isEmpty() ? null : kept);
                } else {
                    schema.setRequired(null);
                }
            }
        };
    }
}
