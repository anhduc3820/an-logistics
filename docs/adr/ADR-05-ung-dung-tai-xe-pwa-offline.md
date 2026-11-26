# ADR-05: Ứng dụng tài xế là PWA, ghi trước trên IndexedDB, gửi sau

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27, sớm hơn mốc M2 dự kiến). Bộ thử trên thiết bị tuần 2–4 vẫn chạy; kết quả không đạt thì xem lại theo mục "Xem lại khi"
- **Thay thế:** –
- **Liên quan:** ADR-06, ADR-07, ADR-08, ADR-19 (SPA tĩnh) · Đ-03, Đ-10, Đ-18, Đ-19 · tab 5

## Bối cảnh

- Tài xế dùng điện thoại của mình: Android tầm thấp lẫn iPhone. Công ty không muốn tốn phí và thời gian duyệt của kho ứng dụng ở giai đoạn 1.
- Tài xế hay ở nơi mất sóng (kho, khu công nghiệp, đường đèo). Thao tác đã làm ngoài thực tế không được mất, cũng không được ghi trùng khi gửi lại.
- Một người phát triển: không đủ sức duy trì ba mã nguồn (web, Android, iOS).
- Giới hạn đã biết của PWA: không chạy nền khi tắt màn hình, iPhone không có Background Sync, Safari xoá dữ liệu sau 7 ngày nếu chưa cài vào màn hình chính.

## Quyết định

- Ứng dụng tài xế là **PWA** React 19 + Vite 8 ở đường dẫn `/driver/`, build tĩnh, Caddy phục vụ (ADR-19).
  - `vite-plugin-pwa` với Workbox, chiến lược `injectManifest`; cập nhật kiểu `prompt`.
  - Service worker chỉ precache giao diện và nhận thông báo đẩy, không cache phản hồi API.
- **Ghi trước, gửi sau:**
  - Mọi thao tác ghi vào IndexedDB (Dexie): bảng `outbox`, `blobs`, bản sao chuyến. Giao diện hiện kết quả ngay.
  - Bộ đồng bộ chạy trong trang (khoá bằng Web Locks), không dựa vào Background Sync. Nó gửi ảnh trước qua URL ký sẵn, rồi gửi sự kiện theo lô ≤ 50, rồi kéo thay đổi.
- Sự kiện tài xế theo ADR-06.
- **Thiết bị hỗ trợ:**
  - Android 10+ với Chrome; iOS 16.4+ với Safari.
  - Trên iPhone bắt buộc cài vào màn hình chính mới cho đăng nhập.
  - Gọi `navigator.storage.persist()` sau khi đăng nhập.
- Header `X-App-Version` trên mọi yêu cầu. Máy chủ nhận ít nhất hai phiên bản gần nhất; cũ hơn thì trả 426 (Đ-03).

## Phương án đã xem xét

- **Ứng dụng Android/iOS cài đặt (Kotlin/Swift) ngay từ đầu:** chạy nền, lấy vị trí liên tục. Nhưng phí và thời gian duyệt của kho ứng dụng; hai mã nguồn; cập nhật chậm.
- **React Native hoặc Flutter:** một mã nguồn. Nhưng vẫn qua kho ứng dụng, thêm chuỗi build di động, một người khó duy trì cùng web.
- **Web thường, chỉ chạy khi có mạng:** đơn giản nhất. Nhưng mất thao tác ở nơi mất sóng, không đạt yêu cầu cốt lõi.

## Hệ quả

- Vị trí liên tục không lấy từ điện thoại mà từ thiết bị giám sát hành trình (ADR-08).
- Thông báo đẩy qua Web Push (ADR-16); không đảm bảo tới nơi. Vì vậy có BR-29: tài xế chưa xem chuyến sau 15 phút thì báo điều phối gọi điện.
- Mỗi lần đổi cấu trúc IndexedDB phải viết hàm nâng cấp Dexie giữ nguyên `outbox` và `blobs`.
- API tài xế (`/api/v1/driver/*`) thiết kế để ứng dụng cài đặt sau này dùng lại được.
- Đợt 0–1 phải có bộ thử trên thiết bị thật (tab 5). Kết quả là danh sách máy hỗ trợ chính thức.

## Xem lại khi

- Thử trên thiết bị ở M2 không đạt: mất dữ liệu, hao pin trên 15% trong 8 giờ, thông báo không hiện trên iPhone đã cài.
- Nhà cung cấp thiết bị giám sát hành trình không có API (ADR-08), nên cần điện thoại theo dõi vị trí nền: cân nhắc ứng dụng cài đặt.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-26: thêm header phiên bản và mã 426 (Đ-03), log từ ứng dụng (Đ-10), màn hình giấy vận tải xem khi mất sóng (Đ-18), nút gọi trực SOS (Đ-19); xác nhận build tĩnh với Caddy (ADR-19).
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt (sớm hơn M2; thử trên thiết bị vẫn làm ở tuần 2–4).
