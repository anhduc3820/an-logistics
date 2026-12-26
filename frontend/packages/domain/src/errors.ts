/** Bảng ánh xạ mã lỗi ổn định từ máy chủ (tab 4 § Mã lỗi) sang thông báo tiếng Việt thân thiện. */
export const ERROR_MESSAGES: Readonly<Record<string, string>> = {
  MALFORMED_REQUEST: 'Dữ liệu gửi lên không đúng định dạng.',
  UNAUTHENTICATED: 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
  SESSION_REVOKED: 'Phiên đăng nhập đã bị thu hồi từ thiết bị khác. Vui lòng đăng nhập lại.',
  FORBIDDEN: 'Bạn không có quyền thực hiện thao tác này.',
  PASSWORD_CHANGE_REQUIRED: 'Bạn cần đổi mật khẩu trước khi tiếp tục.',
  NOT_FOUND: 'Không tìm thấy dữ liệu yêu cầu.',
  VERSION_CONFLICT: 'Dữ liệu vừa được người khác cập nhật. Vui lòng tải lại trước khi lưu.',
  INVALID_STATE_TRANSITION: 'Trạng thái hiện tại không cho phép thực hiện thao tác này.',
  DUPLICATE: 'Dữ liệu bị trùng với bản ghi đã có.',
  WARNINGS_NOT_ACKNOWLEDGED: 'Có cảnh báo cần xác nhận trước khi tiếp tục.',
  VALIDATION_FAILED: 'Vui lòng kiểm tra lại các thông tin nhập vào.',
  VEHICLE_NOT_ELIGIBLE: 'Xe không đủ điều kiện để thực hiện chuyến này.',
  DRIVER_NOT_ELIGIBLE: 'Tài xế không đủ điều kiện để thực hiện chuyến này.',
  PROOF_REQUIRED: 'Chưa đủ bằng chứng bắt buộc theo yêu cầu khách hàng.',
  PERIOD_NOT_READY: 'Kỳ còn dữ liệu đang chờ xử lý, chưa chốt được.',
  PERIOD_CLOSED: 'Kỳ bảng kê đã chốt, không thể chỉnh sửa dữ liệu thuộc kỳ này.',
  SPLIT_EXCEEDS_PARENT: 'Khối lượng tách vượt quá đơn hàng gốc.',
  REASON_REQUIRED: 'Vui lòng chọn lý do trước khi thực hiện.',
  LAST_USER_MANAGER: 'Không thể bỏ quyền quản lý tài khoản của người quản trị cuối cùng.',
  APP_VERSION_UNSUPPORTED: 'Phiên bản ứng dụng đã cũ. Vui lòng tải lại trang để cập nhật.',
  RATE_LIMITED: 'Bạn thao tác quá nhanh. Vui lòng thử lại sau ít phút.',
  INTERNAL_ERROR: 'Hệ thống gặp sự cố tạm thời. Vui lòng thử lại sau.',
};

export function errorMessageOf(code: string | null | undefined, fallback?: string): string {
  if (code && code in ERROR_MESSAGES) {
    return ERROR_MESSAGES[code] ?? ERROR_MESSAGES['INTERNAL_ERROR'] ?? 'Có lỗi xảy ra.';
  }
  return fallback ?? ERROR_MESSAGES['INTERNAL_ERROR'] ?? 'Có lỗi xảy ra.';
}
