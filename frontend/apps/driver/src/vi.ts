export const vi = {
  appName: 'TMS Tài xế',
  loading: 'Đang tải...',
  install: {
    title: 'Cài ứng dụng ra Màn hình chính',
    subtitle: 'Cài ứng dụng để nhận thông báo chuyến mới và không bị mất dữ liệu khi mất sóng.',
    iosTitle: 'Hướng dẫn trên iPhone (Safari)',
    iosSteps: [
      '1. Bấm biểu tượng Chia sẻ ở thanh dưới cùng của Safari.',
      '2. Kéo xuống chọn "Thêm vào Màn hình chính".',
      '3. Bấm "Thêm", sau đó đóng Safari và mở biểu tượng TMS Tài xế trên Màn hình chính.',
    ],
    androidTitle: 'Hướng dẫn trên Android (Chrome)',
    androidSteps: [
      '1. Bấm dấu ba chấm ở góc trên bên phải Chrome.',
      '2. Chọn "Cài đặt ứng dụng" hoặc "Thêm vào Màn hình chính".',
      '3. Bấm "Cài đặt" và mở từ Màn hình chính.',
    ],
    iosBlockedNotice:
      'Trên iPhone, bạn cần mở ứng dụng từ biểu tượng trên Màn hình chính mới đăng nhập được.',
    continueToLogin: 'Tiếp tục đăng nhập',
    showGuideButton: 'Hướng dẫn cài ứng dụng',
  },
  login: {
    title: 'Đăng nhập tài xế',
    phoneLabel: 'Số điện thoại',
    phonePlaceholder: '0901234567 hoặc +84901234567',
    passwordLabel: 'Mật khẩu',
    passwordPlaceholder: 'Nhập mật khẩu',
    submit: 'Đăng nhập',
    submitting: 'Đang đăng nhập...',
    invalidInput: 'Vui lòng nhập đầy đủ số điện thoại và mật khẩu.',
    failed: 'Đăng nhập thất bại. Vui lòng kiểm tra số điện thoại hoặc mật khẩu.',
  },
  consent: {
    title: 'Đồng ý chia sẻ vị trí trong ca',
    intro:
      'Ứng dụng chỉ ghi nhận vị trí khi bạn đang trong ca làm việc và đã bấm đồng ý, nhằm hỗ trợ điều phối và chứng minh mốc giao nhận.',
    bullets: [
      'Chỉ thu vị trí trong ca làm việc; tự động ngừng ngay khi bạn kết ca.',
      'Bạn có thể rút đồng ý bất cứ lúc nào trong ứng dụng.',
      'Nếu không đồng ý, bạn vẫn nhận và hoàn thành chuyến bình thường (chỉ không gửi toạ độ).',
    ],
    accept: 'Tôi đồng ý chia sẻ vị trí trong ca',
    decline: 'Không chia sẻ vị trí, tiếp tục',
    saving: 'Đang lưu lựa chọn...',
    error: 'Không thể lưu lựa chọn lúc này. Vui lòng thử lại.',
  },
  home: {
    online: 'Đã kết nối mạng',
    offline: 'Đang ngoại tuyến — thao tác được lưu trên máy',
    pendingSync: (count: number) => `Còn ${String(count)} mục chờ gửi`,
    allSynced: 'Đã đồng bộ tất cả',
    pendingWarning: (minutes: number) =>
      `Có dữ liệu chờ gửi quá ${String(minutes)} phút. Vui lòng kiểm tra kết nối mạng.`,
    syncNow: 'Đồng bộ ngay',
    syncing: 'Đang đồng bộ...',
    shiftOpen: 'Đang trong ca làm việc',
    shiftClosed: 'Chưa mở ca làm việc',
    endShift: 'Kết thúc ca',
    endShiftConfirm: 'Đã ghi nhận yêu cầu kết thúc ca.',
    consentActive: 'Đang bật chia sẻ vị trí trong ca',
    consentInactive: 'Đang tắt chia sẻ vị trí',
    withdrawConsent: 'Tắt chia sẻ vị trí',
    grantConsent: 'Bật chia sẻ vị trí',
    updateAvailable: 'Đã có phiên bản ứng dụng mới.',
    updateNow: 'Cập nhật ngay',
    tripsEmpty: 'Chưa có chuyến được giao. Danh sách chuyến sẽ hiển thị tại đây.',
    logout: 'Đăng xuất',
    logoutBlockedPending:
      'Không thể đăng xuất khi còn dữ liệu chưa gửi lên máy chủ. Vui lòng chờ đồng bộ xong.',
    hotlineLabel: 'Đường dây nóng SOS',
    rejectedCount: (count: number) =>
      `Có ${String(count)} sự kiện bị máy chủ từ chối và đã gửi log kỹ thuật.`,
  },
  upgrade: {
    title: 'Cần cập nhật ứng dụng',
    description:
      'Phiên bản ứng dụng hiện tại đã cũ. Dữ liệu bạn vừa gửi đã được lưu an toàn. Vui lòng tải lại để cập nhật phiên bản mới nhất.',
    reloadButton: 'Tải lại để cập nhật',
  },
} as const;
