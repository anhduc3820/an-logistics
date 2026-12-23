package vn.anlogistics.tms.shared;

/**
 * Kho tệp tạm thời không dùng được: mất kết nối, quá thời hạn, quá tải, lỗi máy chủ hoặc quyền của kho. Gửi lại sau có
 * thể thành công, nên trả 503 chứ không coi là lỗi của dữ liệu gửi lên.
 */
public class StorageUnavailableException extends RuntimeException {

    public StorageUnavailableException(Throwable cause) {
        super("File storage is unavailable", cause);
    }
}
