package vn.anlogistics.tms.execution;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import io.restassured.http.ContentType;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.BucketAlreadyExistsException;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.execution.domain.ProofKind;
import vn.anlogistics.tms.execution.infrastructure.ProofObjectVerifier;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;

/**
 * Kiểm thử tích hợp {@code POST /api/v1/driver/uploads} và xác thực tệp trên RustFS thật (P11-T02; tab 5 § Ảnh và chữ
 * ký, Đ-30, Đ-39).
 */
class DriverUploadsIT extends IntegrationTestBase {

    private static final String TEST_BUCKET = "tms-it-proofs";
    private static final String TEST_PASS = "AnLog!2026#Test";
    private static final byte[] JPEG_BYTES =
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 10, 20, 30, 40};
    private static final byte[] PNG_BYTES =
            new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PolicyReloader reloader;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    ProofObjectVerifier verifier;

    @DynamicPropertySource
    static void s3Properties(DynamicPropertyRegistry registry) {
        String endpoint = startS3();
        registry.add("tms.storage.mode", () -> "s3");
        registry.add("tms.storage.s3.endpoint", () -> endpoint);
        registry.add("tms.storage.s3.region", () -> "ap-southeast-1");
        registry.add("tms.storage.s3.access-key", () -> "test-access");
        registry.add("tms.storage.s3.secret-key", () -> "test-secret-key");
        registry.add("tms.storage.s3.path-style-access", () -> "true");
        registry.add("tms.storage.s3.bucket-proofs", () -> TEST_BUCKET);
    }

    @BeforeAll
    static void ensureBucket() {
        String endpoint = startS3();
        // RustFS chạy vùng us-east-1: tạo bucket ở vùng khác bị từ chối vì LocationConstraint không khớp
        try (S3Client s3 = S3Client.builder()
                .region(Region.US_EAST_1)
                .endpointOverride(URI.create(endpoint))
                .serviceConfiguration(
                        S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .credentialsProvider(
                        StaticCredentialsProvider.create(AwsBasicCredentials.create("test-access", "test-secret-key")))
                .build()) {
            // RustFS đã nghe cổng chưa chắc đã nhận S3: thử lại tới khi tạo được hoặc bucket đã có
            RuntimeException last = null;
            for (int attempt = 0; attempt < 30; attempt++) {
                try {
                    s3.createBucket(
                            CreateBucketRequest.builder().bucket(TEST_BUCKET).build());
                    return;
                } catch (BucketAlreadyOwnedByYouException | BucketAlreadyExistsException exists) {
                    return;
                } catch (RuntimeException e) {
                    last = e;
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(interrupted);
                    }
                }
            }
            throw new IllegalStateException("Không tạo được bucket thử nghiệm trên RustFS", last);
        }
    }

    @Test
    void presignsPutToRustFsAndVerifiesChecksumAndMagicBytes() throws Exception {
        UUID companyId = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        var driver =
                TestAccounts.createWithPassword(jdbc, reloader, companyId, passwordEncoder.encode(TEST_PASS), "DRIVER");
        var session = loginDriver(driver);

        UUID proofId = UUID.randomUUID();
        String key = "proofs/" + companyId + "/2026/12/" + proofId + ".jpg";
        String sha256Hex =
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(JPEG_BYTES));

        var presigned = given().port(port)
                .cookie("SESSION", session.cookie())
                .cookie("XSRF-TOKEN", session.xsrf())
                .header("X-XSRF-TOKEN", session.xsrf())
                .header("X-App-Version", "1.0.0")
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "key",
                        key,
                        "contentType",
                        "image/jpeg",
                        "contentLength",
                        JPEG_BYTES.length,
                        "sha256",
                        sha256Hex))
                .post("/api/v1/driver/uploads")
                .then()
                .statusCode(200)
                .body("key", equalTo(key))
                .extract();

        String uploadUrl = presigned.path("url");
        Map<String, String> headers = presigned.path("headers");

        // Chưa tải lên thì ProofObjectVerifier từ chối để tài xế thử lại
        assertThat(verifier.verify(companyId, key, ProofKind.PHOTO))
                .isEqualTo(new ProofObjectVerifier.VerificationResult.Invalid("PROOF_NOT_UPLOADED"));

        // Gửi sai nội dung (khác SHA-256) lên URL ký sẵn bị S3/RustFS từ chối hoặc không khớp checksum
        var badPut = putToPresignedUrl(uploadUrl, headers, PNG_BYTES);
        if (badPut.statusCode() < 400) {
            assertThat(verifier.verify(companyId, key, ProofKind.PHOTO))
                    .isInstanceOf(ProofObjectVerifier.VerificationResult.Invalid.class);
        }

        // Gửi đúng byte JPEG và đúng SHA-256
        var okPut = putToPresignedUrl(uploadUrl, headers, JPEG_BYTES);
        assertThat(okPut.statusCode()).as("PUT %s", okPut.body()).isBetween(200, 299);

        var verified = verifier.verify(companyId, key, ProofKind.PHOTO);
        assertThat(verified).isInstanceOf(ProofObjectVerifier.VerificationResult.Verified.class);
        var obj = ((ProofObjectVerifier.VerificationResult.Verified) verified).object();
        assertThat(obj.proofId()).isEqualTo(proofId);
        assertThat(obj.sha256Hex()).isEqualTo(sha256Hex);
        assertThat(obj.bytes()).isEqualTo(JPEG_BYTES.length);
    }

    @Test
    void rejectsOversizedOrForeignCompanyUploadRequest() throws Exception {
        UUID companyId = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        var driver =
                TestAccounts.createWithPassword(jdbc, reloader, companyId, passwordEncoder.encode(TEST_PASS), "DRIVER");
        var session = loginDriver(driver);

        String sha256Hex =
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(JPEG_BYTES));
        String validKey = "proofs/" + companyId + "/2026/12/" + UUID.randomUUID() + ".jpg";

        // Quá 2 MB -> 422
        given().port(port)
                .cookie("SESSION", session.cookie())
                .cookie("XSRF-TOKEN", session.xsrf())
                .header("X-XSRF-TOKEN", session.xsrf())
                .header("X-App-Version", "1.0.0")
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "key",
                        validKey,
                        "contentType",
                        "image/jpeg",
                        "contentLength",
                        3 * 1024 * 1024,
                        "sha256",
                        sha256Hex))
                .post("/api/v1/driver/uploads")
                .then()
                .statusCode(422);

        // Khoá của công ty khác -> 422
        String foreignKey = "proofs/" + UUID.randomUUID() + "/2026/12/" + UUID.randomUUID() + ".jpg";
        given().port(port)
                .cookie("SESSION", session.cookie())
                .cookie("XSRF-TOKEN", session.xsrf())
                .header("X-XSRF-TOKEN", session.xsrf())
                .header("X-App-Version", "1.0.0")
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "key",
                        foreignKey,
                        "contentType",
                        "image/jpeg",
                        "contentLength",
                        JPEG_BYTES.length,
                        "sha256",
                        sha256Hex))
                .post("/api/v1/driver/uploads")
                .then()
                .statusCode(422);
    }

    private record DriverSession(String cookie, String xsrf) {}

    private DriverSession loginDriver(TestAccounts.CreatedAccount account) {
        var res = given().port(port)
                .contentType(ContentType.JSON)
                .body(Map.of("phone", account.phone(), "password", TEST_PASS, "client", "DRIVER_PWA"))
                .post("/api/v1/auth/login")
                .then()
                .statusCode(200)
                .extract();
        String sessionCookie = res.cookie("SESSION");
        String xsrf = res.cookie("XSRF-TOKEN");
        if (xsrf == null) {
            xsrf = given().port(port)
                    .cookie("SESSION", sessionCookie)
                    .get("/api/v1/me")
                    .then()
                    .statusCode(200)
                    .extract()
                    .cookie("XSRF-TOKEN");
        }
        return new DriverSession(sessionCookie, xsrf == null ? "" : xsrf);
    }

    private static HttpResponse<String> putToPresignedUrl(String url, Map<String, String> headers, byte[] payload)
            throws Exception {
        var builder = HttpRequest.newBuilder(URI.create(url)).PUT(HttpRequest.BodyPublishers.ofByteArray(payload));
        headers.forEach(builder::header);
        return HttpClient.newHttpClient().send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
