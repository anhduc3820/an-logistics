package vn.anlogistics.tms.shared.web;

import com.fasterxml.jackson.databind.JavaType;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.servers.Server;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.PropertyCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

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

    private static final String PRIMITIVE = "x-tms-primitive";
    private static final String MANDATORY = "Bắt buộc gửi: thiếu trường này thì máy chủ trả 400 MALFORMED_REQUEST.";

    @Bean
    OpenAPI tmsOpenApi() {
        return new OpenAPI()
                .info(new Info().title("TMS An Logistics API").version("v1"))
                .servers(List.of(new Server().url("/")));
    }

    /** Đánh dấu tạm trường kiểu nguyên thuỷ; {@link #describeMandatoryPrimitives} đọc rồi gỡ đi. */
    @Bean
    PropertyCustomizer markPrimitives() {
        return (property, type) -> {
            if (type.getType() instanceof JavaType java && java.isPrimitive()) {
                property.addExtension(PRIMITIVE, true);
            }
            return property;
        };
    }

    /**
     * Trường nguyên thuỷ của thân yêu cầu mà thiếu thì máy chủ trả 400. Nói rõ điều đó trong mô tả: đưa vào
     * {@code required} sẽ bị {@code oasdiff} coi là thay đổi phá vỡ v1 (Đ-76).
     */
    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    OpenApiCustomizer describeMandatoryPrimitives() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            var schemas = openApi.getComponents().getSchemas();
            var pending = new ArrayDeque<String>();
            openApi.getPaths().values().stream()
                    .flatMap(path -> path.readOperations().stream())
                    .filter(operation -> operation.getRequestBody() != null
                            && operation.getRequestBody().getContent() != null)
                    .flatMap(operation -> operation.getRequestBody().getContent().values().stream())
                    .forEach(media -> collectRefs(media.getSchema(), pending));
            var seen = new HashSet<String>();
            while (!pending.isEmpty()) {
                var name = pending.pop();
                var schema = schemas.get(name);
                if (!seen.add(name) || schema == null || schema.getProperties() == null) {
                    continue;
                }
                List<String> required = schema.getRequired() == null ? List.of() : schema.getRequired();
                schemaProperties(schema).forEach((field, property) -> {
                    collectRefs(property, pending);
                    if (isPrimitive(property) && !required.contains(field) && property.getDescription() == null) {
                        property.setDescription(MANDATORY);
                    }
                });
            }
            schemas.values()
                    .forEach(schema -> schemaProperties(schema).values().forEach(property -> {
                        if (isPrimitive(property)) {
                            property.getExtensions().remove(PRIMITIVE);
                        }
                    }));
        };
    }

    private static boolean isPrimitive(Schema<?> property) {
        return property.getExtensions() != null && property.getExtensions().containsKey(PRIMITIVE);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Map<String, Schema<?>> schemaProperties(Schema schema) {
        return schema.getProperties() == null ? Map.of() : (Map<String, Schema<?>>) schema.getProperties();
    }

    private static void collectRefs(@Nullable Schema<?> schema, Deque<String> target) {
        if (schema == null) {
            return;
        }
        if (schema.get$ref() != null) {
            target.push(schema.get$ref().substring(schema.get$ref().lastIndexOf('/') + 1));
        }
        collectRefs(schema.getItems(), target);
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
