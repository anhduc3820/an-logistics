# Bảng người giữ vai trò (bản cho khách xác nhận)

> Bản nháp P24-T01, theo Đ-46 điểm 3. **Chưa có xác nhận của khách.** Chỉ ghi chức danh, không số điện thoại. Tài khoản `prod` chỉ tạo sau khi bảng này được xác nhận.

| Chức danh (khách điền) | Vai trò hệ thống | Quyền thêm so với mặc định | Ghi chú |
| --- | --- | --- | --- |
| `[chờ khách]` Điều phối viên, kiêm lập bảng kê | Điều phối (`DISPATCHER`) | `statement.export` (xuất bảng kê) | Sửa được số liệu sau hoàn thành nhưng không tự duyệt lần sửa vượt ngưỡng (BR-22) |
| `[chờ khách]` HCNS hoặc kế toán | Kế toán (`ACCOUNTANT`) | không | Duyệt lần sửa vượt ngưỡng, chốt kỳ, đề nghị mở lại kỳ |
| `[chờ khách]` Ban giám đốc | Ban giám đốc (`DIRECTOR`) | không | Duyệt mở lại kỳ (BR-25), xem báo cáo, nhận SOS khi bị leo thang |
| `[chờ khách]` Người quản trị hệ thống | Quản trị (`ADMIN`) | không | Tạo tài khoản, đổi quyền; mọi thao tác được ghi nhật ký |
| Tài xế (7 người) | Tài xế (`DRIVER`) | không | Chỉ thấy chuyến của mình |

Một người có thể giữ nhiều vai trò, nhưng hai cặp dưới đây phải là **hai người khác nhau**:

1. Người sửa số liệu sau hoàn thành (Điều phối) và người xác nhận lần sửa vượt ngưỡng (Kế toán): hệ thống chặn tự duyệt, nên nếu một người giữ cả hai vai trò thì lần sửa vượt ngưỡng không ai duyệt được.
2. Người đề nghị mở lại kỳ (Kế toán) và người duyệt (Ban giám đốc).

Việc không cho một nhóm xem dữ liệu nào đó (ví dụ HCNS không xem bảng kê) làm bằng quyền của vai trò, không cần phạm vi theo khách hàng (Đ-46 điểm 4).
