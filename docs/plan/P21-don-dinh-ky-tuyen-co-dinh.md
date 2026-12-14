# P21 · Đơn định kỳ cho tuyến cố định

> Sau khảo sát · Chức năng: ORD-06 (kéo lên từ giai đoạn 2) · BR mới do P18-T05 đặt mã · Cần xong trước: P18-T05 (đặc tả), P19-T03 · Nhánh gợi ý: `feat/ORD-06-*`

> **Cập nhật 2026-12-14 (ưu tiên hơn nội dung bên dưới nếu vênh):** Đ-49, BR-31, BR-32. Quyền dùng `order.write`/`order.read` (không thêm `order.recurring.manage`). Lần chạy ghi ở `ordering.recurring_order_runs`; khoá `order.recurring_lead_days = 1`; ngày nghỉ dùng `skip_dates` của mẫu.

## Mục tiêu

Khoảng 60% chuyến của khách là tuyến cố định lặp hằng ngày/hằng tuần (câu 14), trong khi chỉ có một điều phối viên (câu 20) nhận đơn qua Zalo, điện thoại, WeChat. Hệ thống tự sinh đơn từ mẫu định kỳ để điều phối chỉ còn xem lại và gán xe, không phải nhập lại.

## Đọc trước (bắt buộc)

- Đ-xx của P18-T05 cho đơn định kỳ và các mục tab đã sửa theo nó (tab 2 thuật ngữ và BR, tab 3 bảng, tab 4 API, tab 7 quyền).
- `docs/02-nghiep-vu.md` BR-01, BR-02 (đơn sinh ra phải qua cùng kiểm tra như đơn nhập tay), § Đơn.
- `docs/01-kien-truc.md` § việc nền (ShedLock + `@Scheduled`, đánh dấu `@SystemOnly`, Đ-32).
- `docs/plan/P08-don-hang.md` (cách `CreateOrderUseCase` kiểm tra và phát `OrderCreated`).

## Task

### P21-T01 · Mô hình và lưu trữ

- Bảng `ordering.recurring_orders` theo tab 3 sau P18-T05: khách, hợp đồng, điểm (tham chiếu địa điểm thường dùng), hàng, loại xe, yêu cầu chứng từ, lịch lặp (ngày trong tuần, khung giờ tương đối), ngày bắt đầu/kết thúc, `paused_at`, `archived_at`, đủ cột chuẩn và `version`.
- Bảng nhật ký sinh `ordering.recurring_order_runs (recurring_order_id, business_date, order_id)` có ràng buộc duy nhất `(recurring_order_id, business_date)` để chạy lại không sinh trùng.
- Domain thuần: tính các ngày cần sinh trong khoảng `[hôm nay, hôm nay + N]` (N là khoá cài đặt, ví dụ `order.recurring_lead_days = 1`), bỏ ngày nghỉ của công ty nếu có danh mục.
- Kiểm thử: jqwik cho hàm lịch lặp (không sinh ngoài khoảng hiệu lực, không trùng, đúng ngày trong tuần, theo giờ Việt Nam).

### P21-T02 · Use case và việc nền

- CRUD mẫu (`@RequiresPermission(order.recurring.manage)` hoặc quyền P18-T05 đặt), tạm dừng/tiếp tục, xem trước "sẽ sinh các đơn ngày …".
- Việc nền `@Scheduled` + ShedLock, `@SystemOnly`: mỗi mẫu mỗi ngày gọi đúng đường tạo đơn hiện có (cùng kiểm tra BR-01/BR-02, cùng `OrderCreated`), nguồn đơn ghi là định kỳ, có liên kết về mẫu.
- Đơn đã sinh là đơn bình thường: sửa, huỷ, tách như ORD-02/03; sửa mẫu không đổi đơn đã sinh.
- Kiểm thử: IT chạy việc nền hai lần cùng ngày → một đơn; mẫu tạm dừng → không đơn; mẫu hết hạn hợp đồng → không đơn; BR mới có ca đúng và vi phạm; ma trận quyền 5 vai trò cho endpoint mới.

### P21-T03 · Màn hình

- Danh sách mẫu định kỳ, form tạo từ đầu hoặc "Lưu đơn này thành định kỳ" từ chi tiết đơn (dùng lại form P19-T03).
- Bảng điều phối đánh dấu đơn sinh từ mẫu; nếu mẫu có xe/tài xế quen (tuỳ chọn) thì chỉ gợi ý khi gán, vẫn qua BR-07/BR-08.
- Chuỗi giao diện trong `vi.ts`; Playwright: tạo mẫu → chạy việc nền (endpoint thử chỉ ở profile e2e) → đơn xuất hiện trên bảng điều phối.

## Tiêu chí ra phase

- [ ] Đơn sinh ra không trùng khi chạy lại hoặc chạy trên hai máy (ShedLock + ràng buộc duy nhất).
- [ ] Mọi BR mới có ca đúng và vi phạm; `openapi.yaml`, migration, tab 2/3/4/7 cập nhật trong cùng PR.
- [ ] Khách nhập thử các tuyến cố định thật trên `staging` và xác nhận đơn sinh đúng một tuần.

## Điểm chặn / câu hỏi

- Danh sách tuyến cố định và lịch chạy thật (P18-T01).
- Có danh mục ngày nghỉ lễ không (chưa có trong đặc tả); nếu không thì điều phối huỷ tay đơn ngày lễ.
