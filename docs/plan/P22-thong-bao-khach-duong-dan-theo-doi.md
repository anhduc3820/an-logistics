# P22 · Thông báo cho khách và đường dẫn theo dõi đơn

> Sau khảo sát · Chức năng: đường dẫn theo dõi cho khách, thông báo tự động cho khách (kéo lên từ giai đoạn 2) · Cần xong trước: P18-T04 (ADR-28), P18-T05 (đặc tả), P20-T01, P03 (SES, tên miền) · Nhánh gợi ý: `feat/TRK-04-tracking-link`, `feat/notify-email`, `feat/notify-zalo-zns`

> **Cập nhật 2026-12-14 (ưu tiên hơn nội dung bên dưới nếu vênh):** Đ-47, ADR-28. Mã: đường dẫn theo dõi là TRK-04, thông báo là PLT-07. Đường dẫn `/t/{code}`, trang HTML dựng ở máy chủ, phân hệ `notification` (được gọi `tracking`). Không gửi người nhận hàng.

## Mục tiêu

Khách muốn khách hàng của họ tự theo dõi đơn và lấy chứng từ (câu 54) và muốn thông báo tự động qua Zalo, Mail, WeChat (câu 55). Bước này làm phần rẻ và chắc trước: một **đường dẫn theo dõi** cho mỗi đơn, gửi qua **email**, và **nút sao chép** để điều phối dán vào Zalo/WeChat. Zalo ZNS chỉ bật khi khách có OA và mẫu tin đã duyệt. Tài khoản đăng nhập cho khách hàng (CUS-01…04) vẫn ở giai đoạn 3.

## Đọc trước (bắt buộc)

- ADR-28 và các mục tab 1, 6, 7 do P18-T04/T05 viết (người nhận, sự kiện gửi, dữ liệu hiện trên trang theo dõi, hạn đường dẫn).
- `docs/dinh-chinh-dac-ta.md` Đ-25 (đường dẫn công khai `/p/{code}`: cách sinh mã, giới hạn tần suất, `@PublicEndpoint`), Đ-22/ADR-22 (dữ liệu xuyên phân hệ qua sự kiện).
- `docs/04-api-su-kien.md` § Sự kiện (`OrderCreated`, `StopTaskCompleted`, `TripCompleted`…).
- `docs/07-bao-mat.md` § Dữ liệu cá nhân (không lộ vị trí khi xe không đi tới điểm của người xem; không lộ điểm của khách khác).
- `docs/08-ha-tang-van-hanh.md` (Caddy, Route 53, SSM) để thêm SES.

## Task

### P22-T01 · Trang theo dõi đơn công khai

- Đường dẫn ngoài `/api` theo đặc tả P18-T05 (ví dụ `/t/{code}`), mã ngẫu nhiên khó đoán, có hạn, thu hồi được; Caddy định tuyến như `/p/`.
- Dữ liệu: trạng thái đơn và từng điểm của chính đơn đó, giờ dự kiến/thực tế, vị trí xe **chỉ khi** xe đang trên đường tới điểm của đơn này, ảnh giao hàng và ảnh chứng từ khi đã giao. Đọc từ mô hình đọc dựng bằng sự kiện (ADR-22), không JOIN chéo schema; phân hệ sở hữu theo P18-T05.
- `@PublicEndpoint`, giới hạn tần suất theo IP và theo mã; không trả số điện thoại tài xế, không trả điểm khác trên chuyến.
- Kiểm thử: không lộ điểm của khách khác cùng chuyến; mã hết hạn → 404; vượt tần suất → 429; ẩn vị trí khi xe đang tới điểm khác.

### P22-T02 · Gửi email (Amazon SES)

- Terraform: SES identity cho tên miền, DKIM/SPF/DMARC trên Route 53, quyền gửi cho vai trò EC2; kiểm thử bằng `infra/tests/terraform-check.sh` (mock provider). Chủ dự án xin rời sandbox SES.
- `OutboundMessageSender` (interface theo ADR-28) với `SesEmailSender`; mẫu email Thymeleaf tiếng Việt; gửi bất đồng bộ từ listener (`@ApplicationModuleListener`, `@SystemOnly`, idempotent theo khoá sự kiện + người nhận).
- Sự kiện gửi theo P18-T05 (ví dụ: đã lấy hàng, đã giao kèm đường dẫn theo dõi, giao thất bại, bảng kê đã sẵn sàng). Tuỳ chọn bật/tắt theo khách hàng và theo liên hệ, lưu ở `masterdata`, chép sang người gửi qua sự kiện.
- Nhật ký gửi (thành công, lỗi, bị trả về) để điều phối xem; không log địa chỉ email ở dạng đầy đủ.
- Kiểm thử: IT với SES giả (WireMock hoặc LocalStack nếu đã dùng); gửi lại cùng sự kiện không gửi hai lần.

### P22-T03 · Nút "Sao chép đường dẫn" cho Zalo/WeChat

- Ở chi tiết đơn và bảng điều phối: sao chép câu thông báo ngắn kèm đường dẫn theo dõi để dán vào Zalo/WeChat của khách. Chỉ frontend, chuỗi trong `vi.ts`.

### P22-T04 · Zalo ZNS (chỉ khi khách có OA và mẫu tin đã duyệt)

- `ZaloZnsSender` sau `OutboundMessageSender`; mẫu tin, token OA làm mới định kỳ (SSM); số điện thoại bên nhận lấy từ đơn, chuẩn hoá E.164.
- Chi phí mỗi tin ghi vào kế hoạch; giới hạn số tin mỗi đơn.
- Kiểm thử: WireMock với phản hồi thật (thành công, sai mẫu, hết hạn token).
- Task này `CHẶN` tới khi khách có OA đã xác thực doanh nghiệp.

### P22-T05 · Màn hình cấu hình và nhật ký

- Ở khách hàng: bật kênh, chọn sự kiện, danh sách email nhận. Ở đơn: lịch sử thông báo đã gửi.
- Playwright: giao xong một điểm → có email trong hộp thư giả → mở đường dẫn theo dõi thấy ảnh giao hàng.

## Tiêu chí ra phase

- [ ] Trang theo dõi qua kiểm thử bảo mật (không lộ dữ liệu khách khác, có hạn, có giới hạn tần suất); tab 7 ghi rõ dữ liệu hiện công khai.
- [ ] Email thật gửi được từ `staging` sau khi SES ra khỏi sandbox.
- [ ] `openapi.yaml`, migration, Terraform và tab 1/4/6/7 cập nhật cùng PR.

## Điểm chặn / câu hỏi

- ADR-28 và đặc tả P18-T05.
- Tên miền và SES cần tài khoản AWS (P03).
- Zalo OA, WeChat: tài khoản doanh nghiệp của khách.
