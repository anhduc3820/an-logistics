package vn.anlogistics.tms.execution.domain;

import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/**
 * Quy tắc khoá S3 và tham số tải tệp bằng chứng của tài xế (tab 3 § Khối lượng, phân vùng và thời hạn lưu; tab 5 § Ảnh
 * và chữ ký; Đ-39): {@code proofs/{companyId}/{yyyy}/{mm}/{proofId}.{jpg|png}}, tối đa 2 MB, kèm SHA-256.
 */
public final class DriverUploadKeyPolicy {

    public static final int MAX_BYTES = 2 * 1024 * 1024; // 2 MB (tab 5 § Ảnh và chữ ký)

    private static final Pattern KEY_PATTERN = Pattern.compile(
            "^proofs/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})/(20\\d{2})/(0[1-9]|1[0-2])/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\\.(jpg|png)$");
    private static final Pattern SHA256_HEX_PATTERN = Pattern.compile("^[0-9a-f]{64}$");
    private static final Map<String, String> CONTENT_TYPE_TO_EXT = Map.of("image/jpeg", "jpg", "image/png", "png");

    private DriverUploadKeyPolicy() {}

    public record ValidatedUploadRequest(
            UUID proofId, String key, String contentType, long contentLength, String sha256Hex, String sha256Base64) {}

    public record ParsedProofKey(UUID companyId, UUID proofId, String extension) {}

    public static ValidatedUploadRequest validateUploadRequest(
            UUID callerCompanyId, String key, String contentType, long contentLength, String sha256) {
        String expectedExt = CONTENT_TYPE_TO_EXT.get(contentType);
        if (expectedExt == null) {
            throw invalid("contentType", "UNSUPPORTED_FILE_TYPE", "Chỉ nhận ảnh JPEG hoặc chữ ký PNG");
        }
        if (contentLength <= 0 || contentLength > MAX_BYTES) {
            throw invalid("contentLength", "FILE_TOO_LARGE", "Tệp bằng chứng phải từ 1 byte đến 2 MB");
        }
        ParsedProofKey parsed = parseKey(key);
        if (parsed == null || !parsed.companyId().equals(callerCompanyId)) {
            throw invalid("key", "INVALID_PROOF_KEY", "Khoá tệp bằng chứng không hợp lệ");
        }
        if (!parsed.extension().equals(expectedExt)) {
            throw invalid("key", "CONTENT_TYPE_MISMATCH", "Đuôi tệp không khớp Content-Type");
        }
        if (sha256 == null) {
            throw invalid("sha256", "INVALID_CHECKSUM", "Thiếu mã kiểm tra SHA-256");
        }
        String normalizedSha = sha256.trim().toLowerCase(Locale.ROOT);
        if (!SHA256_HEX_PATTERN.matcher(normalizedSha).matches()) {
            throw invalid("sha256", "INVALID_CHECKSUM", "SHA-256 phải gồm 64 ký tự hex");
        }
        byte[] digest = HexFormat.of().parseHex(normalizedSha);
        String base64 = Base64.getEncoder().encodeToString(digest);
        return new ValidatedUploadRequest(parsed.proofId(), key, contentType, contentLength, normalizedSha, base64);
    }

    public static boolean isValidKeyForKind(UUID companyId, String key, ProofKind kind) {
        ParsedProofKey parsed = parseKey(key);
        if (parsed == null || !parsed.companyId().equals(companyId)) {
            return false;
        }
        return ("." + parsed.extension()).equals(kind.expectedExtension());
    }

    public static UUID extractProofId(String key) {
        ParsedProofKey parsed = parseKey(key);
        if (parsed == null) {
            throw new IllegalArgumentException("Khoá bằng chứng không hợp lệ: " + key);
        }
        return parsed.proofId();
    }

    private static ParsedProofKey parseKey(String key) {
        if (key == null) {
            return null;
        }
        Matcher m = KEY_PATTERN.matcher(key);
        if (!m.matches()) {
            return null;
        }
        return new ParsedProofKey(UUID.fromString(m.group(1)), UUID.fromString(m.group(4)), m.group(5));
    }

    private static BusinessRuleViolation invalid(String field, String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation(field, code, message)));
    }
}
