# P18 · Chốt yêu cầu từ khảo sát và cập nhật đặc tả

> Sau khảo sát (12/2026) · Chức năng: không có mã mới, chỉ tài liệu · Cần xong trước: – (làm ngay) · Nhánh gợi ý: `docs/P18-*`
>
> Nguồn: báo cáo `docs/danh-gia/2026-12-14-doi-chieu-khao-sat-khach-hang.md`. **Không gồm tính cước** (câu 44, 60): chủ dự án tạm gác ngày 2026-12-14.

> **Cập nhật 2026-12-14:** biên bản khách được thay tạm bằng `docs/khao-sat/2026-12-quyet-dinh.md` (chủ dự án duyệt). ADR nào "không làm" thì vẫn ghi quyết định với trạng thái "Đã chốt".

## Mục tiêu

Biến câu trả lời khảo sát thành quyết định có ghi chép, rồi sửa đặc tả **trước** khi viết mã cho các phase P19…P26. Phase này không viết mã ứng dụng. Mọi chức năng kéo lên từ giai đoạn 2/3 phải có mục trong tab liên quan (bảng, API, quyền, BR) và một mục Đ-xx hoặc ADR, đúng quy tắc "tài liệu không nói thì không đoán".

## Đọc trước (bắt buộc)

- Báo cáo đối chiếu ở trên, mục 2 (bảng 68 câu), 3, 4, 5.
- `docs/00-tong-quan.md` § Phạm vi giai đoạn 1 và giả định thiết kế.
- `docs/02-nghiep-vu.md` § Quy tắc nghiệp vụ, § Dữ kiện phát sinh, § Chỉ số vận hành.
- `docs/07-bao-mat.md` § Quyền (ma trận 5 vai trò).
- `docs/adr/README.md` (quy trình và mẫu ADR); `docs/dinh-chinh-dac-ta.md` mục cuối (Đ-45 còn mở).
- `docs/ke-hoach-phat-trien-du-an.pdf` mục 6.2, 6.3 (mô tả chức năng giai đoạn 2/3 đang kéo lên).

## Task

### P18-T01 · Buổi làm việc với khách (chủ dự án chủ trì, agent soạn tài liệu)

- Agent soạn `docs/khao-sat/2026-12-cau-hoi-lan-2.md` từ báo cáo mục 5, **bỏ câu 1 (cước)**, gộp thêm câu 58, 59, 64, 68 còn trống. Mỗi câu kèm 2–3 phương án và hệ quả (thời gian, chi phí AWS/tin nhắn/tài khoản nhà phát triển), để khách chọn thay vì trả lời mở.
- Câu bắt buộc phải có đáp án trước khi làm phase tương ứng:

  | Câu | Chặn |
  | --- | --- |
  | Ứng dụng trên kho ứng dụng là bắt buộc khi phát hành hay chấp nhận PWA ở bản đầu? | P23 |
  | Thông báo gửi cho ai (khách, bên nhận, nội bộ), sự kiện nào, kênh nào; có Zalo OA, WeChat doanh nghiệp chưa? | P22 |
  | Người thật → vai trò (ai là Kế toán, ai duyệt sửa số liệu, ai chốt kỳ, HCNS làm gì) | P24-T01, phát hành |
  | "Phân quyền theo nhóm khách hàng" cụ thể là ai không được xem gì | P24-T03 |
  | Chuyến ca đêm tính vào ngày nào; ban đêm ai nhận SOS | P19-T05, P26 |
  | Gaoqi có phải khách 70% không; thu hồi pallet ghi những gì | P25-T01 |
  | Kỳ bảng kê từng khách: ngày lấy hay ngày giao xong | cấu hình hợp đồng (không cần mã) |
  | Đồng ý lưu dữ liệu ở AWS Singapore không; hạn lưu ảnh tối đa | P03, Đ-45 |
  | Tuyến cố định: danh sách tuyến, lịch chạy (ngày trong tuần, giờ), có đổi theo mùa không | P21 |
  | Có muốn báo giờ làm theo ca để HCNS tính tăng ca không (không tính lương) | P26-T01 |

- Kết quả: biên bản `docs/khao-sat/2026-12-bien-ban.md` có chữ ký hoặc email xác nhận của khách.

### P18-T02 · Sửa giả định và phạm vi (tab 00) bằng một Đ-xx

- Đ-xx mới ghi: quy mô thật (7 xe, 7 tài xế, 1 điều phối, 12–20 chuyến/ngày), một bãi xe, ca ngày 8h–20h và ca đêm 17h–2h, Vietmap cho GSHT và đang dùng, kế toán dùng Misa AMIS, các chức năng kéo lên từ giai đoạn 2/3 theo biên bản T01.
- Sửa bảng giả định và đoạn "Không làm ở giai đoạn 1" của tab 00 cho khớp (vẫn giữ "tính cước" ở danh sách không làm).
- Cập nhật `docs/plan/README.md` § Điểm cần chủ dự án quyết: gạch các điểm đã chốt.

### P18-T03 · ADR-27 ứng dụng tài xế trên kho ứng dụng (chỉ khi T01 nói "bắt buộc")

- Phương án đề xuất: **giữ một mã nguồn PWA**, Android đóng gói Trusted Web Activity (Bubblewrap) lên Google Play; iOS dùng vỏ Capacitor có tính năng native (camera, thông báo APNs) để qua xét duyệt mục 4.2 của Apple.
- Phương án đã loại cần ghi: viết lại React Native/Flutter (hai mã nguồn, mất bộ đồng bộ Dexie đã có); chỉ TWA cho cả hai (iOS không có TWA).
- Ghi hệ quả: tài khoản Google Play và Apple Developer do công ty đứng tên (khoảng 25 USD một lần và 99 USD/năm), máy build macOS trên CI, `PushSender` thêm kênh APNs cho bản iOS, ADR-05 được bổ sung (không thay).
- Cập nhật `docs/11-adr.md`, `docs/05-ung-dung-tai-xe.md` (cài đặt, thông báo, thử thiết bị).

### P18-T04 · ADR-28 kênh thông báo ngoài ứng dụng

- Phạm vi theo biên bản: email (Amazon SES), Zalo (ZNS qua Zalo OA), WeChat.
- Đề xuất: email làm ngay; Zalo ZNS là adapter sau interface `OutboundMessageSender`, chỉ bật khi có OA và mẫu tin đã duyệt; WeChat **không tích hợp API** ở bước này (tài khoản Official Account cho doanh nghiệp Việt Nam khó đăng ký), thay bằng nút "Sao chép đường dẫn theo dõi" để điều phối dán vào WeChat.
- Hạ tầng mới (SES, bản ghi DKIM/SPF trên Route 53) nên cần ADR theo quy ước; ghi chi phí tin Zalo vào kế hoạch.
- Cập nhật tab 6 (mục mới "Thông báo ra ngoài"), tab 1 (phân hệ `notification` gửi được ra ngoài), tab 7 (dữ liệu cá nhân gửi cho bên thứ ba: email, số điện thoại bên nhận).

### P18-T05 · Đặc tả các chức năng kéo lên

Viết vào đúng tab, mỗi chức năng một Đ-xx; dùng tên theo thuật ngữ tab 2, thêm thuật ngữ mới vào bảng thuật ngữ:

- **Đơn định kỳ (ORD-06)** cho P21: thực thể `RecurringOrder` (mẫu đơn + lịch lặp), bảng `ordering.recurring_orders`, việc nền sinh đơn, quyền `order.recurring.manage`, API, BR mới (sinh đúng một đơn cho một mẫu một ngày; mẫu tạm dừng không sinh; ngày nghỉ bỏ qua).
- **Đường dẫn theo dõi cho khách** cho P22: đường dẫn công khai mới ngoài `/api` (như `/p/{code}` của Đ-25), dữ liệu hiện ra, hạn dùng, giới hạn tần suất, không lộ điểm của khách khác.
- **Thông báo cho khách** cho P22: sự kiện nào gửi, người nhận lấy từ đâu (liên hệ của khách, bên nhận), tuỳ chọn theo khách hàng.
- **Thu hồi vỏ pallet** (phần nhỏ của MDM-09) cho P25: cờ trên khách, chép vào việc tại điểm lúc gửi chuyến (theo cách của yêu cầu bằng chứng, Đ-24), số vỏ thu về, cột bảng kê.
- **Phạm vi theo khách hàng** (nếu T01 xác nhận) cho P24: bảng gán người dùng với khách, cách đưa vào `AccessScope` khi `order` không được gọi `identity`.
- **Ngày nghiệp vụ của ca đêm** cho P19-T05: tham số giờ cắt ngày, ảnh hưởng tới BR-23, `OVERNIGHT_COUNT`, báo cáo theo ngày.

### P18-T06 · Kế hoạch lại

- Gắn ước lượng (ngày công) cho P19…P26 sau khi T01 chốt; cập nhật bảng phase, đồ thị phụ thuộc trong `docs/plan/README.md`.
- Nếu khách đổi ưu tiên: sửa thứ tự trong README, không sửa phạm vi phase đã viết khi chưa có Đ-xx.

## Tiêu chí ra phase

- [x] Mọi câu trong bảng của T01 có quyết định tạm, hoặc ghi "khách chưa quyết" kèm việc bị chặn (`docs/khao-sat/2026-12-quyet-dinh.md`). Biên bản khách ký: chưa có.
- [x] Tab 00 không còn giả định trái với khảo sát.
- [x] Mỗi chức năng kéo lên có đủ bảng, API, quyền, BR trong tab và một Đ-xx; ADR-27/28 ở trạng thái "Đã chốt".
- [x] `docs/plan/README.md` cập nhật trạng thái và quy mô (số task; chưa gắn ngày công).

## Điểm chặn / câu hỏi

- Lịch họp với khách do chủ dự án sắp xếp (câu 65: "bất kỳ khi nào, báo trước").
- Câu 58 khách "chưa hiểu": cần trình bày danh sách giai đoạn 2 bằng ví dụ màn hình, không gửi bảng mã chức năng.
