package vn.anlogistics.tms.shared;

import java.util.List;
import java.util.Optional;

/**
 * Kiểm tra magic bytes khi nhận file tải lên (tab 7 § Bảo mật ứng dụng): chỉ chấp nhận JPEG, PNG và PDF; không tin
 * Content-Type do trình duyệt gửi.
 */
public final class FileMagicValidator {

    public static final int DEFAULT_MAX_BYTES = 10 * 1024 * 1024; // 10 MB

    public enum MediaType {
        JPEG("image/jpeg", ".jpg"),
        PNG("image/png", ".png"),
        PDF("application/pdf", ".pdf");

        private final String mimeType;
        private final String extension;

        MediaType(String mimeType, String extension) {
            this.mimeType = mimeType;
            this.extension = extension;
        }

        public String mimeType() {
            return mimeType;
        }

        public String extension() {
            return extension;
        }
    }

    private FileMagicValidator() {}

    /** Phát hiện định dạng theo magic bytes; trả về rỗng nếu không thuộc JPEG/PNG/PDF. */
    public static Optional<MediaType> detect(byte[] bytes) {
        if (bytes == null || bytes.length < 4) {
            return Optional.empty();
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return Optional.of(MediaType.JPEG);
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return Optional.of(MediaType.PNG);
        }
        // PDF: %PDF- (25 50 44 46 2D)
        if (bytes.length >= 5
                && bytes[0] == 0x25
                && bytes[1] == 0x50
                && bytes[2] == 0x44
                && bytes[3] == 0x46
                && bytes[4] == 0x2D) {
            return Optional.of(MediaType.PDF);
        }
        return Optional.empty();
    }

    /** Kiểm tra kích thước và magic bytes; ném 422 VALIDATION_FAILED nếu rỗng, quá lớn hoặc sai định dạng. */
    public static MediaType validate(byte[] bytes, int maxBytes) {
        if (bytes == null || bytes.length == 0) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation("file", "EMPTY_FILE", "Tệp không được để trống")));
        }
        if (bytes.length > maxBytes) {
            throw new BusinessRuleViolation(
                    ErrorCode.VALIDATION_FAILED,
                    List.of(new FieldViolation(
                            "file", "FILE_TOO_LARGE", "Dung lượng tối đa " + (maxBytes / (1024 * 1024)) + " MB")));
        }
        return detect(bytes)
                .orElseThrow(() -> new BusinessRuleViolation(
                        ErrorCode.VALIDATION_FAILED,
                        List.of(new FieldViolation(
                                "file", "UNSUPPORTED_FILE_TYPE", "Chỉ hỗ trợ tệp JPEG, PNG hoặc PDF"))));
    }
}
