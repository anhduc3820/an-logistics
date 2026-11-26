# ADR-03: PostgreSQL 18 + PostGIS 3.6, mỗi phân hệ một schema

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27)
- **Thay thế:** –
- **Liên quan:** ADR-01, ADR-10, ADR-11, ADR-14 · Đ-05, Đ-09, Đ-13, Đ-14 · tab 3

## Bối cảnh

- Dữ liệu không gian là lõi: địa điểm có bán kính, kiểm vị trí tại điểm (geofence), đo quãng đường từ điểm vị trí, bản đồ đội xe.
- Số liệu đối soát phải chính xác tuyệt đối: kg, m³, km, thời gian chờ. Bảng kê đã chốt phải bất biến.
- Lộ trình hạ tầng: mức A tự chạy trên EC2, mức B chuyển sang RDS. Hai mức phải cùng phiên bản để chuyển chỉ bằng sao lưu và khôi phục.
- Ranh giới phân hệ (ADR-01) phải thấy được cả trong cơ sở dữ liệu, để không ai "tiện tay" JOIN sang bảng của phân hệ khác.

## Quyết định

- **PostgreSQL 18 + PostGIS 3.6**, một cơ sở dữ liệu cho cả ứng dụng.
- **Mỗi phân hệ một schema** trùng tên phân hệ; riêng `order` dùng schema `ordering` vì `order` là từ khoá SQL.
- Quy ước chính (chi tiết ở tab 3):
  - toạ độ `geography(Point,4326)`;
  - số đo `numeric`, không dùng `float`;
  - thời gian `timestamptz`, lưu UTC;
  - liệt kê là `text` + `CHECK`, không dùng kiểu `enum` của PostgreSQL;
  - khoá chính `uuid` (ADR-14).
- Khoá ngoại chỉ trong cùng schema. Tham chiếu sang schema khác là cột `uuid` trần. Không JOIN xuyên schema; ngoại lệ duy nhất là `reporting` đọc qua view chỉ đọc.
- **Flyway** quản lý migration; không sửa migration đã commit; thay đổi phá vỡ làm hai bước.
- Ghi dùng Spring Data JPA (Hibernate Spatial); đọc danh sách, báo cáo dùng `JdbcClient` với SQL viết tay.
- Ứng dụng chạy bằng vai trò `tms_app` không có quyền DDL; việc tạo phân vùng đi qua hàm `SECURITY DEFINER` (Đ-09).

## Phương án đã xem xét

- **MySQL 8:** quen thuộc, có trên RDS. Nhưng hỗ trợ không gian yếu hơn PostGIS nhiều (thiếu `geography`, ít hàm đo khoảng cách theo mét); không có `CHECK` mạnh, partition linh hoạt như PostgreSQL.
- **Một schema chung:** đơn giản. Nhưng ranh giới phân hệ chỉ còn là quy ước; khó cấp quyền theo phân hệ và khó tách sau này.
- **Mỗi phân hệ một cơ sở dữ liệu riêng:** ranh giới cứng nhất. Nhưng mất giao dịch chung với outbox (ADR-04); vận hành và sao lưu nhiều cơ sở dữ liệu.

## Hệ quả

- Kiểm thử tích hợp chạy trên PostGIS thật (Testcontainers `postgis/postgis:18-3.6`, `ddl-auto=validate`).
- Phân hệ cần dữ liệu của phân hệ khác phải gọi API hoặc nhận sự kiện, không đọc bảng (ADR-22).
- Bảng `location_points` phân vùng theo tháng; việc nền tạo trước phân vùng 2 tháng.
- Nâng PostgreSQL lên bản lớn mới thì phải nâng đồng thời ảnh Docker, Testcontainers và (ở mức B) RDS.

## Xem lại khi

- Một phân hệ được tách thành dịch vụ riêng: schema của nó chuyển sang cơ sở dữ liệu riêng.
- Dữ liệu vượt 20 GB hoặc bộ nhớ thường xuyên trên 85%: lên mức B (RDS), không đổi ADR này.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-26: bổ sung DDL các bảng còn thiếu và quyền cơ sở dữ liệu (Đ-05, Đ-09, Đ-13, Đ-14).
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
