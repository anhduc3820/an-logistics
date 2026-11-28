# P16 · Báo cáo vận hành, giấy vận tải PDF

> Đợt 6 · Chức năng: RPT-03, phần in PDF của DSP-01 (Đ-18) · Cần xong trước: P15-T04 (thư viện PDF đã chốt) · Nhánh gợi ý: `feat/RPT-03-*`, `feat/DSP-01-waybill-pdf`

## Mục tiêu

Ban giám đốc và điều phối xem báo cáo vận hành và bảng chỉ số theo ngày, xe, tài xế, khách hàng; điều phối in giấy vận tải PDF cho chuyến.

## Đọc trước (bắt buộc)

- `docs/02-nghiep-vu.md` § Chỉ số vận hành (công thức đề xuất, chốt ở M1), § Dữ kiện phát sinh
- `docs/01-kien-truc.md` § Nguyên tắc 3 (ngoại lệ: `reporting` đọc qua view chỉ đọc), § Lộ trình mở rộng (bản sao đọc sau này)
- `docs/03-co-so-du-lieu.md` § Quyền cơ sở dữ liệu (`tms_readonly`), § Chỉ mục
- `docs/04-api-su-kien.md` § Theo dõi… (`/reports/operations`, `/reports/kpis`), § Đơn hàng và điều phối (`/trips/{id}/waybill.pdf`)
- `docs/dinh-chinh-dac-ta.md` Đ-18 (giấy vận tải: trường, số phiên bản)
- `docs/05-ung-dung-tai-xe.md` § Giấy vận tải (dùng chung danh sách trường với app)
- `docs/bao-cao-cong-nghe.md` § 4.6 (RPT-03), § 4.4 (DSP-01: Thymeleaf cho giấy vận tải); `docs/adr/ADR-17-xuat-pdf.md` (kết quả ở P15-T04)

## Task

### P16-T01 · View chỉ đọc trong schema `reporting`

- Migration tạo view trong `reporting` trên các schema vận hành (ngoại lệ duy nhất được JOIN xuyên schema); `tms_readonly` chỉ `SELECT` view, không đọc bảng vị trí chi tiết.
- Một view cho mỗi nhóm chỉ số ở tab 2 § Chỉ số vận hành; loại trừ chuyến/đơn huỷ trừ khi ghi rõ; trung vị và phân vị 90 bằng `percentile_cont`.
- Kiểm thử: mỗi công thức một kiểm thử trên dữ liệu dựng tay biết trước kết quả.

### P16-T02 · API báo cáo và xuất

- `GET /reports/operations?from=&to=&groupBy=`, `GET /reports/kpis` (`report.read`); xuất Excel (`report.export`) qua `export_jobs` và POI.
- Kiểm thử quyền; `EXPLAIN ANALYZE` trên dữ liệu 1 năm (dùng khi P17-T03 có `--days=365`).

### P16-T03 · Giấy vận tải PDF

- `GET /trips/{id}/waybill.pdf` (`trip.read`): Thymeleaf + thư viện PDF đã chốt; danh sách trường dùng chung nguồn với `packages/domain` (định nghĩa một lần, sinh cho cả hai phía hoặc kiểm thử so khớp); in số phiên bản giấy vận tải.
- Kiểm thử: PDF có đủ trường bắt buộc; đổi xe/tài xế/điểm thì số phiên bản tăng.

### P16-T04 · Màn hình báo cáo

- Apache ECharts + antd `Table`; lọc theo ngày, xe, tài xế, khách; nút xuất.

## Tiêu chí ra phase

- [ ] Mọi chỉ số ở tab 2 có view và kiểm thử công thức.
- [ ] Giấy vận tải PDF khớp màn hình giấy vận tải trên app.

## Điểm chặn / câu hỏi

- Công thức chỉ số chốt ở M1 (tab 2 ghi "bản đề xuất"); nếu khách đổi công thức thì sửa tab 2 trước.
- Trường bắt buộc của giấy vận tải: đối chiếu NĐ 158/2024 (sửa bởi NĐ 218/2026) trước khi phát hành.
