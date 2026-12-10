package vn.anlogistics.tms.dispatch.domain;

import org.jspecify.annotations.Nullable;

/**
 * Kiểm tra bằng chứng hoàn thành việc tại điểm theo yêu cầu đã chép từ khách hàng vào {@code stop_tasks} lúc gửi chuyến
 * (BR-12, Đ-24).
 */
public final class TaskProofPolicy {

    public static final String ERROR_PROOF_REQUIRED = "PROOF_REQUIRED";

    private TaskProofPolicy() {}

    public static @Nullable String validate(
            ProofRequirements requirements,
            int photoCount,
            boolean hasSignature,
            int documentPhotoCount,
            @Nullable String recipientName) {
        if (photoCount < requirements.requiredPhotos()) {
            return ERROR_PROOF_REQUIRED;
        }
        if (requirements.signatureRequired() && !hasSignature) {
            return ERROR_PROOF_REQUIRED;
        }
        if (requirements.documentPhotoRequired() && documentPhotoCount < 1) {
            return ERROR_PROOF_REQUIRED;
        }
        if (requirements.recipientNameRequired() && (recipientName == null || recipientName.isBlank())) {
            return ERROR_PROOF_REQUIRED;
        }
        return null;
    }

    /** Nhập bù (BR-18, Đ-42): ảnh chứng từ của lô thay ảnh, chữ ký, biên bản; tên người nhận vẫn bắt buộc. */
    public static @Nullable String validateBackfill(ProofRequirements requirements, @Nullable String recipientName) {
        if (requirements.recipientNameRequired() && (recipientName == null || recipientName.isBlank())) {
            return ERROR_PROOF_REQUIRED;
        }
        return null;
    }
}
