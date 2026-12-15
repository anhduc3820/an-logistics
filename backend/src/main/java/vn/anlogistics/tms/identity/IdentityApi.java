package vn.anlogistics.tms.identity;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import vn.anlogistics.tms.shared.security.Permission;

/** Giao diện công khai duy nhất của phân hệ identity cho phân hệ khác (tab 1 § Cấu trúc bên trong một phân hệ). */
public interface IdentityApi {

    /** Hồ sơ tối thiểu đọc từ {@code identity.users} cho {@code fleet} (Đ-14: chỉ đọc, không chép sang fleet). */
    record UserProfile(UUID id, String fullName, String phone, boolean active) {}

    /**
     * Danh sách chi nhánh được gán cho người dùng; rỗng nghĩa là thấy mọi chi nhánh (Đ-13, dùng dựng
     * {@link vn.anlogistics.tms.shared.AccessScope}).
     */
    Set<UUID> branchIdsOf(UUID companyId, UUID userId);

    /** Tài xế có đồng ý xử lý dữ liệu vị trí còn hiệu lực với phiên bản chính sách hiện hành không (PLT-06, BR-28). */
    boolean hasActiveLocationConsent(UUID companyId, UUID userId);

    /** Đọc thông tin cơ bản của tài khoản người dùng (Đ-14: dùng cho hồ sơ tài xế trong {@code fleet}). */
    Optional<UserProfile> findUserProfile(UUID companyId, UUID userId);

    /** Tài khoản đang hoạt động có quyền {@code permission}, để {@code notification} chọn người nhận (PLT-03). */
    List<UUID> userIdsWithPermission(UUID companyId, Permission permission);

    /** Đăng ký đẩy của một thiết bị; {@code endpoint} và khoá không được ghi log. */
    record PushSubscription(
            UUID id,
            PushChannel channel,
            @Nullable String endpoint,
            @Nullable String p256dh,
            @Nullable String auth,
            @Nullable String apnsToken) {

        /** Đăng ký Web Push (Chrome, TWA, PWA). */
        public PushSubscription(UUID id, String endpoint, String p256dh, String auth) {
            this(id, PushChannel.WEB_PUSH, endpoint, p256dh, auth, null);
        }

        /** Đăng ký APNs của vỏ iOS (Đ-55). */
        public static PushSubscription apns(UUID id, String apnsToken) {
            return new PushSubscription(id, PushChannel.APNS, null, null, null, apnsToken);
        }
    }

    /** Kênh gửi đẩy của một thiết bị (Đ-55). */
    enum PushChannel {
        WEB_PUSH,
        APNS
    }

    List<PushSubscription> pushSubscriptionsOf(UUID companyId, UUID userId);

    /** Nhà cung cấp báo đăng ký không còn. Chạy trong giao dịch của người gọi. */
    void removePushSubscription(UUID companyId, UUID subscriptionId);
}
