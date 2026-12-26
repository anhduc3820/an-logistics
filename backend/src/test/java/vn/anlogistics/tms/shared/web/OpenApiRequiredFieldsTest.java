package vn.anlogistics.tms.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.yaml.snakeyaml.Yaml;

/** Hợp đồng nói đúng điều máy chủ kiểm: trường nguyên thuỷ của thân yêu cầu nằm trong {@code required} (Đ-77). */
class OpenApiRequiredFieldsTest {

    @Test
    @SuppressWarnings("unchecked")
    void primitiveRequestFieldsAreRequired() throws Exception {
        java.util.Map<String, Object> root;
        try (var in = new FileSystemResource("../api/openapi.yaml").getInputStream()) {
            root = new Yaml().load(in);
        }
        var schemas = (java.util.Map<String, java.util.Map<String, Object>>)
                ((java.util.Map<String, Object>) root.get("components")).get("schemas");

        assertThat(required(schemas, "UpdateVehicleTypeRequest")).contains("archived", "version");
        assertThat(required(schemas, "CreateReasonCodeRequest")).contains("requiresPhoto", "requiresNote");
        assertThat(required(schemas, "CreateLocationRequest")).contains("lat", "lng");
    }

    private static Stream<String> required(java.util.Map<String, java.util.Map<String, Object>> schemas, String name) {
        return ((List<?>) schemas.get(name).getOrDefault("required", List.of()))
                .stream().map(String::valueOf);
    }
}
