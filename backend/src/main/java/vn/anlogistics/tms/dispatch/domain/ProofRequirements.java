package vn.anlogistics.tms.dispatch.domain;

/** Yêu cầu bằng chứng của một việc, chép từ khách lúc gửi chuyến (BR-12, Đ-24). */
public record ProofRequirements(
        int requiredPhotos,
        boolean signatureRequired,
        boolean documentPhotoRequired,
        boolean recipientNameRequired,
        boolean paperworkCollectRequired,
        boolean palletReturnRequired) {

    public static final ProofRequirements NONE = new ProofRequirements(0, false, false, false, false, false);

    public ProofRequirements(
            int requiredPhotos,
            boolean signatureRequired,
            boolean documentPhotoRequired,
            boolean recipientNameRequired,
            boolean paperworkCollectRequired) {
        this(
                requiredPhotos,
                signatureRequired,
                documentPhotoRequired,
                recipientNameRequired,
                paperworkCollectRequired,
                false);
    }

    public static ProofRequirements of(
            boolean pickup,
            int pickupMinPhotos,
            int deliveryMinPhotos,
            boolean signatureRequired,
            boolean documentPhotoRequired,
            boolean recipientNameRequired,
            boolean paperworkRequired) {
        return of(
                pickup,
                pickupMinPhotos,
                deliveryMinPhotos,
                signatureRequired,
                documentPhotoRequired,
                recipientNameRequired,
                paperworkRequired,
                false);
    }

    /**
     * Việc lấy chỉ cần số ảnh lấy hàng; chữ ký, biên bản, người nhận, thu chứng từ và số pallet (BR-33) là yêu cầu của
     * việc giao.
     */
    public static ProofRequirements of(
            boolean pickup,
            int pickupMinPhotos,
            int deliveryMinPhotos,
            boolean signatureRequired,
            boolean documentPhotoRequired,
            boolean recipientNameRequired,
            boolean paperworkRequired,
            boolean palletReturnRequired) {
        return pickup
                ? new ProofRequirements(pickupMinPhotos, false, false, false, false, false)
                : new ProofRequirements(
                        deliveryMinPhotos,
                        signatureRequired,
                        documentPhotoRequired,
                        recipientNameRequired,
                        paperworkRequired,
                        palletReturnRequired);
    }
}
