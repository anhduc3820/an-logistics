package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class FileMagicValidatorTest {

    @Test
    void detectsJpegPngAndPdf() {
        var jpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00};
        var png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        var pdf = new byte[] {0x25, 0x50, 0x44, 0x46, 0x2D, 0x31, 0x2E, 0x37};

        assertThat(FileMagicValidator.validate(jpeg, FileMagicValidator.DEFAULT_MAX_BYTES))
                .isEqualTo(FileMagicValidator.MediaType.JPEG);
        assertThat(FileMagicValidator.validate(png, FileMagicValidator.DEFAULT_MAX_BYTES))
                .isEqualTo(FileMagicValidator.MediaType.PNG);
        assertThat(FileMagicValidator.validate(pdf, FileMagicValidator.DEFAULT_MAX_BYTES))
                .isEqualTo(FileMagicValidator.MediaType.PDF);
    }

    @Test
    void rejectsExecutableAndOversizedFiles() {
        var html = "<html><script>alert(1)</script></html>".getBytes();
        assertThatThrownBy(() -> FileMagicValidator.validate(html, FileMagicValidator.DEFAULT_MAX_BYTES))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(ex -> assertThat(((BusinessRuleViolation) ex)
                                .details()
                                .getFirst()
                                .code())
                        .isEqualTo("UNSUPPORTED_FILE_TYPE"));

        var jpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x01};
        assertThatThrownBy(() -> FileMagicValidator.validate(jpeg, 4))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(ex -> assertThat(((BusinessRuleViolation) ex)
                                .details()
                                .getFirst()
                                .code())
                        .isEqualTo("FILE_TOO_LARGE"));

        assertThatThrownBy(() -> FileMagicValidator.validate(new byte[0], 1024))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(ex -> assertThat(((BusinessRuleViolation) ex)
                                .details()
                                .getFirst()
                                .code())
                        .isEqualTo("EMPTY_FILE"));
    }
}
