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

    /**
     * BR-33: việc giao của khách bật thu hồi vỏ pallet chỉ hoàn thành khi có số pallet giao và số vỏ thu về, số nguyên
     * không âm (thu về 0 hợp lệ). Áp cho cả {@code DONE_WITH_ISSUES} và nhập bù.
     */
    public static @Nullable String validatePallets(
            ProofRequirements requirements, @Nullable Integer palletsDelivered, @Nullable Integer palletsReturned) {
        if (!requirements.palletReturnRequired()) {
            return null;
        }
        boolean valid =
                palletsDelivered != null && palletsDelivered >= 0 && palletsReturned != null && palletsReturned >= 0;
        return valid ? null : ERROR_PROOF_REQUIRED;
    }

    /** Nhập bù (BR-18, Đ-42): ảnh chứng từ của lô thay ảnh, chữ ký, biên bản; tên người nhận vẫn bắt buộc. */
    public static @Nullable String validateBackfill(ProofRequirements requirements, @Nullable String recipientName) {
        if (requirements.recipientNameRequired() && (recipientName == null || recipientName.isBlank())) {
            return ERROR_PROOF_REQUIRED;
        }
        return null;
    }
}
