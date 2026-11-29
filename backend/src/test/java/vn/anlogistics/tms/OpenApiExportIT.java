package vn.anlogistics.tms;

import static io.restassured.RestAssured.given;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * Xuất {@code api/openapi.yaml} từ springdoc trong {@code ./mvnw verify}; CI so với bản trong repo (tab 4 § Quy ước
 * API, dòng Tài liệu; báo cáo công nghệ § 2.1). Không dùng plugin Maven của springdoc.
 */
@Import(TestWebSecurityConfig.class)
class OpenApiExportIT extends IntegrationTestBase {

    @LocalServerPort
    int port;

    @Test
    void writesOpenApiYaml() throws Exception {
        var yaml = new String(
                given().port(port)
                        .get("/v3/api-docs.yaml")
                        .then()
                        .statusCode(200)
                        .extract()
                        .asByteArray(),
                StandardCharsets.UTF_8);
        var target = Path.of("..", "api", "openapi.yaml");
        Files.createDirectories(target.getParent());
        Files.writeString(target, yaml.endsWith("\n") ? yaml : yaml + "\n", StandardCharsets.UTF_8);
    }
}
