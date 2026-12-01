---
name: tms-spec
description: Tra cứu đặc tả TMS trong docs/ trước khi viết hoặc sửa mã. Dùng mỗi khi cần biết tên đúng theo thuật ngữ, quy tắc BR-xx, trạng thái, DDL bảng, endpoint và quyền, sự kiện và ai phát/nhận, tham số cài đặt, mã lý do, phân hệ nào được gọi phân hệ nào, thư viện cho chức năng; hoặc khi plan và tài liệu có vẻ vênh nhau.
---

# Tra cứu đặc tả TMS

Mọi nghiệp vụ, bảng, API, quyền đều đã có trong `docs/`. **Tra trước, viết sau. Không tìm thấy thì hỏi, không đoán.**

## Thứ tự ưu tiên nguồn

1. Tab Markdown `docs/00-tong-quan.md` … `docs/11-adr.md` (đã gộp mọi đính chính).
2. `docs/dinh-chinh-dac-ta.md`: **nguồn duy nhất** cho DDL bảng phụ và dữ liệu khởi tạo (vai trò, mã lý do, khoá cài đặt, loại ngoại lệ). Với nội dung khác, nó chỉ là nhật ký lý do; tab thắng nếu khác.
3. `docs/adr/ADR-xx-*.md`: quyết định kỹ thuật; ADR có dòng `> Thay bởi …` thì đọc ADR mới.
4. `docs/bao-cao-cong-nghe.md`: thư viện và kỹ thuật cho từng chức năng.
5. `docs/plan/`: chỉ thứ tự và chia việc. Vênh với 1–4 thì tài liệu đúng, sửa plan.
6. PDF: chỉ tham khảo, không dùng làm căn cứ.

## Tìm ở đâu

| Cần biết | Mở | Cách tìm nhanh (Grep trong `docs/`) |
| --- | --- | --- |
| Tên tiếng Anh bắt buộc của khái niệm | `02-nghiep-vu.md` § Thuật ngữ | `\| <Tên Việt>` hoặc tên Anh |
| Quy tắc BR-xx, hành vi khi vi phạm, tham số kèm mặc định | `02-nghiep-vu.md` § Quy tắc nghiệp vụ | `\| BR-07 \|` |
| Trạng thái chuyến / điểm dừng / việc / đơn | `02-nghiep-vu.md` § Vòng đời trạng thái | `trips.status`, `stops.status`, `orders.status` |
| Dữ kiện phát sinh, chỉ số vận hành | `02-nghiep-vu.md` § Dữ kiện phát sinh, § Chỉ số vận hành | |
| Phân hệ được gọi phân hệ nào | `01-kien-truc.md` § Danh sách phân hệ (cột "Được gọi trực tiếp") | |
| Bố cục trong một phân hệ, việc chạy nền và chu kỳ | `01-kien-truc.md` § Cấu trúc bên trong…, § Việc chạy nền | |
| DDL bảng chính (`orders`, `order_points`, `order_items`, `trips`, `stops`, `stop_tasks`, `work_items`, `driver_events`, `proofs`, `event_locations`, `shifts`, `location_points`, `vehicle_last_positions`, `settlement_periods`, `statement_lines`, `statement_versions`, `audit_log`) | `03-co-so-du-lieu.md` § Bảng chính | `create table <schema>.<bảng>` |
| DDL bảng phụ (mọi bảng còn lại) | `dinh-chinh-dac-ta.md` (Đ-05, Đ-13, Đ-14, Đ-23…) | `create table <schema>.<bảng>`; bảng trỏ ở `03-co-so-du-lieu.md` § Các bảng còn lại |
| Quy ước cột, kiểu, liệt kê, xoá, JSONB | `03-co-so-du-lieu.md` § Quy ước | |
| Chỉ mục, quyền DB (`tms_app`…), thời hạn lưu, phân vùng, đặt tên migration | `03-co-so-du-lieu.md` § Chỉ mục…, § Quyền cơ sở dữ liệu, § Khối lượng…, § Migration | |
| Quy ước REST, phân trang, lỗi, `Idempotency-Key`, `version` | `04-api-su-kien.md` § Quy ước API, § Mã lỗi | |
| Endpoint, quyền cần, mã chức năng | `04-api-su-kien.md` § Danh mục endpoint | đường dẫn, vd. `/trips/{id}/assign` |
| Sự kiện: ai phát, khi nào, ai nhận, mang dữ liệu gì | `04-api-su-kien.md` § Sự kiện nghiệp vụ; dữ liệu đầy đủ ở Đ-07, Đ-24 | tên sự kiện, vd. `TripCompleted` |
| Loại sự kiện tài xế, payload, tiền điều kiện, kết quả lô | `05-ung-dung-tai-xe.md` § Loại sự kiện, § Gói gửi và kết quả | tên loại, vd. `TASK_COMPLETED` |
| Ảnh, vị trí, thông báo đẩy, giấy vận tải, SOS, cài đặt PWA | `05-ung-dung-tai-xe.md` các mục cùng tên | |
| Adapter bên ngoài (GSHT, tìm địa chỉ, bản đồ, Web Push, xuất file) | `06-tich-hop-ben-ngoai.md` | |
| Ma trận 5 vai trò × 32 quyền, đăng nhập, phiên, dữ liệu cá nhân | `07-bao-mat.md` § Quyền, § Đăng nhập và phiên, § Dữ liệu cá nhân | mã quyền, vd. `trip.dispatch` |
| Vai trò mặc định | `dinh-chinh-dac-ta.md` Đ-11 | |
| Mã lý do theo nhóm, khoá cài đặt kèm mặc định, loại ngoại lệ | `dinh-chinh-dac-ta.md` Đ-12 | khoá, vd. `geofence.default_radius_m` |
| Quy tắc hạng GPLX | `dinh-chinh-dac-ta.md` Đ-14 | `license_class_rules` |
| Hàng còn trên xe / giấy vận tải / SOS | `dinh-chinh-dac-ta.md` Đ-17 / Đ-18 / Đ-19 | |
| Casbin: mô hình, nơi lưu, điểm kiểm, kiểm thử | `bao-cao-cong-nghe.md` § 3; ADR-18, 21, 23, 25 | |
| Redis: khoá cache, được/không được cache | `bao-cao-cong-nghe.md` § 2.7; ADR-20 | |
| Thư viện, kỹ thuật, kiểm thử trọng tâm cho một mã chức năng | `bao-cao-cong-nghe.md` § 4.1–4.6 | mã, vd. `\| DSP-02 \|` |
| Cơ chế dùng chung (nhật ký, khoá lạc quan, ID, lỗi, file, SSE) | `bao-cao-cong-nghe.md` § 5 | |
| Hạ tầng, CI/CD, sao lưu, giám sát | `08-ha-tang-van-hanh.md` | |
| Quy ước mã, kiểm thử, 10 luồng đầu cuối, Definition of Done | `09-quy-chuan-phat-trien.md` | |
| Chức năng thuộc đợt nào, API, BR liên quan | `10-ke-hoach-dot.md` § Truy vết chức năng | mã chức năng |
| Quyết định kỹ thuật, lý do, phương án đã loại | `11-adr.md` (mục lục) → `docs/adr/` | `ADR-xx` |
| Vì sao một chỗ được sửa so với bản gốc | `dinh-chinh-dac-ta.md` mục Đ-xx | `Đ-xx` |

## Cách trích dẫn

Khi dùng một dữ kiện từ tài liệu để viết mã, plan, hay trả lời, ghi kèm `docs/<file>.md:<dòng>` (lấy số dòng từ Grep). Plan chi tiết và mô tả PR phải có mục "Căn cứ" liệt kê các trích dẫn này.

Câu hỏi dài hoặc cần đọc nhiều file: giao cho subagent `spec-navigator` để giữ ngữ cảnh chính gọn; nó trả lời kèm trích dẫn.

## Khi tài liệu không đủ

- **Tài liệu im lặng** (không có cột, không nói sự kiện mang gì, không có mã lỗi): dừng, hỏi chủ dự án, không tự thêm.
- **Tài liệu tự mâu thuẫn**: trích cả hai chỗ, hỏi chủ dự án.
- **Chủ dự án đã chốt**: sửa tab liên quan, thêm mục Đ-xx mới vào cuối `dinh-chinh-dac-ta.md` (và bảng tổng ở đầu file); nếu là quyết định kỹ thuật thì thêm ADR mới theo `docs/adr/README.md`. Không sửa ADR cũ, chỉ thêm dòng `> Thay bởi …` và dòng lịch sử. Tất cả trong cùng PR với mã.
- Khi một quyết định đổi, quét mọi tab có nhắc tới nó (Grep), không chỉ tab chính.

## Lưu ý cho môi trường Windows

Tên file PDF có ký tự Unicode: chép ra tên ASCII rồi mới chạy `pdftotext -enc UTF-8 -layout`. Thường không cần mở PDF.
