package vn.anlogistics.tms.execution.domain;

import vn.anlogistics.tms.shared.FileMagicValidator;

/** Loại bằng chứng của sự kiện tài xế (tab 2 § Thuật ngữ, tab 3 {@code execution.proofs.kind}). */
public enum ProofKind {
    PHOTO(".jpg", FileMagicValidator.MediaType.JPEG),
    SIGNATURE(".png", FileMagicValidator.MediaType.PNG),
    DOCUMENT_PHOTO(".jpg", FileMagicValidator.MediaType.JPEG),
    ODOMETER_PHOTO(".jpg", FileMagicValidator.MediaType.JPEG);

    private final String expectedExtension;
    private final FileMagicValidator.MediaType expectedMediaType;

    ProofKind(String expectedExtension, FileMagicValidator.MediaType expectedMediaType) {
        this.expectedExtension = expectedExtension;
        this.expectedMediaType = expectedMediaType;
    }

    public String expectedExtension() {
        return expectedExtension;
    }

    public FileMagicValidator.MediaType expectedMediaType() {
        return expectedMediaType;
    }
}
