# ADR-01: Một ứng dụng chia phân hệ (modular monolith), kiểm tra ranh giới bằng Spring Modulith

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27). ADR-19 (2026-11-26) đã giữ nguyên Spring Modulith khi chuyển build sang Maven. Thay thế một phần bởi **ADR-24** (vị trí của sự kiện giữa phân hệ)
- **Thay thế:** –
- **Liên quan:** ADR-04 (outbox), ADR-19 (Maven một module), ADR-22 (dữ liệu xuyên phân hệ) · Đ-01, Đ-24 · tab 1, tab 9

## Bối cảnh

- Một người vừa phát triển vừa vận hành. Giai đoạn 1 có 40 chức năng, 5 vai trò, đội 20–30 xe, tối đa 15 người dùng web và 60 tài xế.
- Nghiệp vụ có nhiều phần tách bạch: danh mục, đơn, điều phối, thực hiện chuyến, vị trí, chứng từ, đối soát. Mỗi phần có vòng đời và quy tắc riêng.
- Kế hoạch giai đoạn 2–3 có cổng khách hàng, nhiều công ty dùng chung (PTN-01), lượng vị trí có thể tăng mạnh. Khi đó có thể phải tách riêng một phần, ví dụ `tracking`.
- Không có ngân sách và người để chạy nhiều dịch vụ, nhiều cơ sở dữ liệu, tracing phân tán.

## Quyết định

- **Một file JAR, một container**, chia thành **14 phân hệ** (Đ-01). Mỗi phân hệ là một package gốc `vn.anlogistics.tms.<tên>`: `shared`, `settings`, `identity`, `audit`, `notification`, `masterdata`, `fleet`, `order`, `dispatch`, `execution`, `tracking`, `documents`, `settlement`, `reporting`.
- **Cấu trúc trong phân hệ:**
  - công khai: `<Module>Api.java` và package `events/`;

    > Thay bởi ADR-24: sự kiện giữa phân hệ nằm trong `shared.events.<phân hệ phát>`; mỗi phân hệ chỉ còn `<Module>Api.java` là công khai.

  - nội bộ: `web/`, `application/` (một use case một lớp, một giao dịch), `domain/` (không import Spring), `infrastructure/`.
- **Phân hệ được gọi phân hệ nào** do bảng ở tab 1 quy định (bản đã sửa theo Đ-24). Ngoài bảng đó thì chỉ giao tiếp qua sự kiện (ADR-04). Dữ liệu cần mà không được gọi thì chép lúc xảy ra hoặc mang theo sự kiện (ADR-22).
- **Spring Modulith kiểm ranh giới:** kiểm thử `ApplicationModules.of(TmsApplication.class).verify()` chạy trong `./mvnw verify`; vi phạm là build lỗi. ArchUnit kiểm thêm các quy tắc Modulith không có (`domain/` không import Spring, use case có đánh dấu quyền).
- Mỗi phân hệ một schema cơ sở dữ liệu (ADR-03), không JOIN và không khoá ngoại xuyên schema.

## Phương án đã xem xét

- **Microservices ngay từ đầu:** tách triển khai, scale riêng. Nhưng một người không vận hành nổi; chi phí hạ tầng tăng nhiều lần; giao dịch xuyên dịch vụ phức tạp; chưa phần nào cần scale riêng.
- **Một khối không chia phân hệ:** nhanh lúc đầu. Nhưng phụ thuộc chằng chịt theo thời gian, không tách được `tracking` hay `settlement` khi cần.
- **Maven nhiều module, mỗi phân hệ một module:** ranh giới do trình biên dịch giữ. Nhưng trùng việc với Modulith và `pom.xml` phức tạp; đã loại ở ADR-19.

## Hệ quả

- Lập trình phải tuân bảng phụ thuộc; thêm một chiều gọi mới là thay đổi kiến trúc, cần ADR (hoặc mục Đ-xx kèm ADR).
- Use case không gọi nội bộ của phân hệ khác; kiểm thử Modulith `@ApplicationModuleTest` cho từng phân hệ.
- Đường tách một phân hệ thành dịch vụ riêng: chuyển nơi nhận sự kiện sang SQS (Modulith externalization), thay `<Module>Api` bằng client HTTP. Không phải viết lại nghiệp vụ.
- Vì chạy chung tiến trình, một phân hệ ngốn bộ nhớ hoặc CPU ảnh hưởng tới tất cả. Việc nặng (xuất file lớn) chạy bất đồng bộ qua `shared.export_jobs`.

## Xem lại khi

- Một phân hệ cần scale riêng: lượng vị trí vượt vài trăm xe (tách `tracking`), hoặc cổng khách hàng có tải khác hẳn.
- Có thêm nhóm phát triển cần triển khai độc lập.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-26: số phân hệ sửa từ 12 thành 14 (Đ-01); bảng phụ thuộc sửa theo Đ-24; ADR-19 giữ Spring Modulith với Maven một module.
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
- 2026-11-27: vị trí sự kiện giữa phân hệ thay bởi ADR-24 (Đ-28: nghe sự kiện cũng là phụ thuộc, tránh vòng).
