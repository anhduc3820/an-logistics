# P19 · Sửa nhanh cho khớp cách khách vận hành

> Sau khảo sát · Chức năng: ORD-01, DSP-02, DOC-01, RPT-01, RPT-03, DSP-06 (sửa nhỏ, không thêm chức năng) · BR-09, BR-18, BR-23 · Cần xong trước: T01…T04 làm ngay; T05…T08 cần Đ-xx của P18-T05 hoặc câu trả lời P18-T01 · Nhánh gợi ý: `fix/ORD-01-wechat-channel`, `feat/DSP-02-default-driver`…

> **Cập nhật 2026-12-14 (ưu tiên hơn nội dung bên dưới nếu vênh):** Đ-48 đã có (T04…T07 không còn chờ). T05 cắt ngày 04:00, tính vào ngày bắt đầu ca. T08 (kích thước pallet) bỏ khỏi đợt này: chưa có quyết định là cần.

## Mục tiêu

Sửa những chỗ hệ thống đang lệch với thực tế khách vừa trả lời, mà không đổi phạm vi giai đoạn 1. Mỗi task nhỏ (dưới ~200 dòng), một PR. Đây là phần nên xong **trước khi phát hành**.

## Đọc trước (bắt buộc)

- Báo cáo `docs/danh-gia/2026-12-14-doi-chieu-khao-sat-khach-hang.md` các mục 3.3, 3.4, 3.6, 3.9, 3.11 và "Mức thấp".
- `docs/03-co-so-du-lieu.md` bảng `orders` (dòng `source_channel`), § Quy ước (không sửa migration đã commit; CHECK thay cho enum).
- `docs/02-nghiep-vu.md` BR-09, BR-18, BR-23, § Dữ kiện phát sinh (Qua đêm, Người bốc xếp), § Chỉ số vận hành (Chứng từ gốc đúng hạn).
- `docs/04-api-su-kien.md` § Đơn hàng và điều phối (đơn, ứng viên xe/tài xế, cảnh báo gán).
- `docs/dinh-chinh-dac-ta.md` Đ-12 (khoá cài đặt), Đ-44 (công thức chỉ số), Đ-24 (dữ liệu xuyên phân hệ).

## Task

### P19-T01 · Kênh nhận đơn WeChat (câu 11)

- Migration mới thay CHECK của `ordering.orders.source_channel` thành `('PHONE','ZALO','WECHAT','EMAIL','OTHER')` (thêm giá trị là thay đổi cộng thêm, không phải hai bước).
- Enum Java, `api/openapi.yaml` (thêm giá trị enum: oasdiff coi là thay đổi cộng thêm), `orderForm.ts`, `vi.ts` (`WECHAT: 'WeChat'`), nhãn ở `packages/domain` nếu có; bộ lọc và file xuất đơn (ORD-05).
- Sửa tab 3 (dòng DDL) và thêm một dòng vào Đ-xx của P18-T02.
- Kiểm thử: tạo đơn `WECHAT` qua API (IT), lọc và xuất theo kênh.

### P19-T02 · Tài xế mặc định theo xe (câu 3)

- Web quản trị: thêm trường "Tài xế mặc định" vào form xe (API đã có `defaultDriverId` trong `VehicleDto`).
- DSP-02: khi điều phối chọn xe, danh sách tài xế đủ điều kiện đưa tài xế mặc định lên đầu và chọn sẵn; vẫn qua đủ BR-08, và nếu tài xế mặc định không đủ điều kiện (nghỉ, GPLX hết hạn, `DRIVER_ON_LEAVE`) thì hiện lý do, không chọn sẵn. `dispatch` được đọc `fleet` (tab 1), nên lấy qua `FleetApi`, không JOIN.
- Kiểm thử: use case danh sách tài xế ứng viên có cờ `defaultForVehicle`; `BR08_defaultDriverStillChecked`; Vitest cho chọn sẵn.

### P19-T03 · "Tạo đơn tương tự" (câu 14, bước tạm trước P21)

- Nút ở chi tiết đơn và dòng danh sách: mở form tạo đơn điền sẵn khách, hợp đồng, điểm, hàng, loại xe, yêu cầu chứng từ; **xoá** khung giờ, mã tham chiếu (PO), ghi chú; `Idempotency-Key` mới.
- Chỉ frontend, dùng `GET /orders/{id}` và `POST /orders` có sẵn. Không có endpoint mới, nên không đổi `openapi.yaml`.
- Kiểm thử: Vitest (map đơn → giá trị form, các trường bị xoá); Playwright thêm một bước vào luồng 1.

### P19-T04 · Hạn nộp chứng từ gốc thành tham số (câu 38)

- Khoá cài đặt mới `paperwork.on_time_days` (mặc định **1**, theo khách: ca ngày nộp trong ngày, ca đêm sáng hôm sau), thêm vào `R__zz_settings_defaults.sql`, bảng khoá ở Đ-12 và màn cài đặt.
- Migration mới tạo lại view `reporting` đang dùng `interval '7 days'`, đọc ngưỡng từ `settings.settings` (mọi phân hệ được đọc `settings`; kiểm lại view được phép đọc schema này theo Đ-44, nếu không thì chép giá trị vào view qua cột tham số).
- Sửa tab 2 § Chỉ số vận hành ("trong 7 ngày" → "trong [paperwork.on_time_days = 1] ngày").
- Kiểm thử: IT chỉ số đúng hạn với ngưỡng 1 và 7.

### P19-T05 · Ngày nghiệp vụ và "qua đêm" cho ca đêm (câu 24, 51) — cần Đ-xx của P18-T05

- Khoá mới, ví dụ `business_day.cutoff_time = "04:00"`: mốc trước giờ này thuộc ngày hôm trước. Áp cho: xếp đơn vào kỳ (BR-23), báo cáo chuyến theo ngày (RPT-03), `OVERNIGHT_COUNT`.
- `OVERNIGHT_COUNT` đếm số lần chuyến còn chạy qua giờ cắt ngày, thay vì qua 00:00, nên chuyến ca đêm 17h–2h không còn bị tính là qua đêm.
- Hàm dùng chung "ngày nghiệp vụ của một thời điểm" đặt ở `shared` (thuần, có kiểm thử), thay cho các chỗ đang `atZone(BUSINESS_ZONE).toLocalDate()`; tìm hết bằng grep.
- Kiểm thử: `BR23_nightShiftTripBelongsToStartDay`, `BR23_lastNightOfMonthStaysInPeriod`, kiểm thử `BillableFactsCalculator` cho chuyến 17h → 01h30 (0 lần qua đêm) và 17h → 05h (1 lần).
- Dữ liệu đã chốt kỳ không tính lại (BR-24).

### P19-T06 · Bắt buộc chọn người bốc xếp khi nhập bù (câu 32) — cần Đ-xx

- Nhập bù (BR-18) và chuyến thuê ngoài bắt buộc gửi `handledBy` cho từng điểm; máy chủ không còn mặc định `WAREHOUSE`, vì với khách này giá trị đó nghĩa là "không tính phí bốc xếp".
- Sự kiện cũ thiếu giá trị vẫn đọc được: giữ dữ kiện cũ nguyên, chỉ chặn sự kiện mới.
- Sửa tab 2 § Dữ kiện phát sinh (cột "Thiếu dữ liệu thì" của dòng Người bốc xếp).
- Kiểm thử: `BR18_backfillRequiresHandledBy`; ứng dụng tài xế giữ mặc định `DRIVER`.

### P19-T07 · Cảnh báo ghép quá số khách trên một chuyến (câu 22)

- BR-09 thêm cảnh báo `MAX_CUSTOMERS_PER_TRIP` khi số khách khác nhau trên chuyến vượt `dispatch.max_customers_per_trip` (mặc định 2). Chỉ cảnh báo, lưu xác nhận như các cảnh báo khác.
- Sửa tab 2 BR-09, tab 4 (mã cảnh báo), Đ-12 (khoá).
- Kiểm thử: `BR09_warnsWhenMoreThanMaxCustomers`, `BR09_noWarningAtLimit`.

### P19-T08 · Kích thước pallet trên đơn (câu 12, ưu tiên thấp)

- Cột tuỳ chọn `pallet_length_cm`, `pallet_width_cm` trên `orders` (migration mới), hiện trên form đơn, chi tiết chuyến của tài xế và giấy vận tải. Chưa kiểm tra xếp vừa thùng.
- Làm sau cùng; bỏ nếu khách nói không cần ở P18-T01.

## Tiêu chí ra phase

- [x] T01…T04 merge, CI xanh, `api/openapi.yaml` và tab liên quan cập nhật trong cùng PR.
- [x] T05…T07 merge sau khi Đ-xx đã có; mỗi BR sửa có ca đúng và ca vi phạm.
- [x] Playwright luồng 1 có bước "tạo đơn tương tự".

## Điểm chặn / câu hỏi

- T05: khách chưa nói chuyến ca đêm thuộc ngày nào (P18-T01). Đề xuất: ngày bắt đầu ca, giờ cắt 04:00.
- T06: đổi mặc định ở tab 2 là thay đổi nghiệp vụ, cần chủ dự án duyệt Đ-xx.
