# 10. Tổng hợp lỗi

Ngày 2026-12-26. Sau đợt kiểm, 15 lỗi đã sửa và kiểm lại trên ứng dụng thật; BUG-007 sửa một phần. Bản sửa ở nhánh `fix/qa-2026-12-26-bugs`, chưa merge.

| Severity | Số lỗi |
|---|---|
| Critical | 0 |
| High | 0 |
| Medium | 5 |
| Low | 11 |
| Tổng | 16 |

| Priority | Số lỗi |
|---|---|
| P0 | 0 |
| P1 | 3 |
| P2 | 7 |
| P3 | 6 |

## Danh sách

| Bug | Trạng thái | Sev | Pri | App | Feature | Tiêu đề |
|---|---|---|---|---|---|---|
| [BUG-001](bugs/BUG-001.md) | Fixed | Medium | P2 | Backend | ADM-ORD-008 | Thu hồi đường dẫn theo dõi thiếu `version` trả 500 |
| [BUG-002](bugs/BUG-002.md) | Fixed | Medium | P1 | Backend | ADM-ORD-001, ADM-ORD-002 | Đơn hàng nhận toạ độ ngoài miền và âm thầm lưu thành vị trí khác |
| [BUG-003](bugs/BUG-003.md) | Fixed | Medium | P2 | Admin | ADM-AUTH-001 | Đăng nhập sai mật khẩu báo "Phiên đăng nhập đã hết hạn" |
| [BUG-004](bugs/BUG-004.md) | Fixed | Medium | P1 | Admin | ADM-MDM-001, 002, 004, 005, 006; ADM-FLT-001, 004; ADM-USR-001; ADM-ROL-001; ADM-SET-002; ADM-AUD-001; ADM-DSP-001 | Trang Admin không báo lỗi khi API lỗi: hiện "Trống" hoặc số 0 như không có dữ liệu |
| [BUG-005](bugs/BUG-005.md) | Fixed | Medium | P1 | Driver | DRV-SYNC-002, DRV-TRIP-005, DRV-SFT-001 | Thao tác của tài xế bị mất nếu app đóng hoặc tải lại khi đang chờ GPS |
| [BUG-006](bugs/BUG-006.md) | Fixed | Low | P2 | Admin | ADM-ORD-001, ADM-ORD-007 | Kế toán và Giám đốc mở được form tạo đơn/mẫu định kỳ dù không có quyền ghi |
| [BUG-007](bugs/BUG-007.md) | Partially fixed | Low | P2 | Backend | ADM-SET-002, ADM-MDM-001, 005, 006 | openapi.yaml ghi trường là tuỳ chọn nhưng máy chủ bắt buộc |
| [BUG-008](bugs/BUG-008.md) | Fixed | Low | P2 | Backend | ADM-AUTH-004 | Kiểm tra dữ liệu chạy trước kiểm tra quyền (thiếu quyền nhận 400/422 thay vì 403) |
| [BUG-009](bugs/BUG-009.md) | Fixed | Low | P3 | Backend | ADM-MDM-002 | Email liên hệ của khách hàng không được kiểm định dạng |
| [BUG-010](bugs/BUG-010.md) | Fixed | Low | P2 | Backend | ADM-FLT-005 | Nhận hạng GPLX không tồn tại |
| [BUG-011](bugs/BUG-011.md) | Fixed | Low | P3 | Backend | ADM-MDM-004 | Nhận mẫu bảng kê không tồn tại và âm thầm xuất theo mẫu chuẩn |
| [BUG-012](bugs/BUG-012.md) | Fixed | Low | P3 | Backend | ADM-DSP-007 | Tiêu đề việc cần xử lý hiện mã nội bộ `ODOMETER_END` |
| [BUG-013](bugs/BUG-013.md) | Fixed | Low | P2 | Admin | ADM-AUTH-003 | Mất mạng lúc mở Admin: quay mãi "Đang kiểm tra phiên đăng nhập..." |
| [BUG-014](bugs/BUG-014.md) | Fixed | Low | P3 | Admin | ADM-MDM-005 | Trang Địa điểm phát sinh lỗi React `use()` trong console |
| [BUG-015](bugs/BUG-015.md) | Fixed | Low | P3 | Admin | ADM-MAP-001 | Bản đồ đội xe hiện thông báo kỹ thuật cho người dùng cuối |
| [BUG-016](bugs/BUG-016.md) | Fixed | Low | P3 | Admin | ADM-HOME-001 | URL không tồn tại chỉ hiện chữ "Not Found" |

## Quan sát không tính là lỗi

- `GET /tracking-links` và `GET /outbound-messages` thiếu `orderId` trả 400 không có `code`.
- `POST /api/v1/orders` không có `Idempotency-Key` vẫn tạo đơn (201).
- Tệp Excel xuất từ danh sách đơn có tên là UUID.
- Trang Đơn hàng khi API 500 vừa báo lỗi vừa hiện bảng "Trống".
- Test `VietmapGeocodingProviderTest.reverseReturnsTheNearestAddressAtThePinnedPoint` lúc đạt lúc trượt (xem 11, mục D).
