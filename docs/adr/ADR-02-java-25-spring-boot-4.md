# ADR-02: Java 25 LTS (Amazon Corretto) và Spring Boot 4.1

- **Ngày:** 2026-11-25
- **Trạng thái:** Đã chốt (2026-11-27)
- **Thay thế:** –
- **Liên quan:** ADR-01, ADR-10, ADR-19 (công cụ build) · tab 1, tab 8, tab 9

## Bối cảnh

- Hệ thống chạy ít nhất 5–7 năm, do một người bảo trì, nên cần nền tảng có hỗ trợ dài và vá bảo mật đều.
- Cần sẵn: kiểm ranh giới phân hệ và outbox sự kiện (Spring Modulith), ORM có PostGIS (Hibernate Spatial), migration (Flyway), phiên trong cơ sở dữ liệu (Spring Session JDBC), kiểm thử với cơ sở dữ liệu thật (Testcontainers).
- Máy chủ là EC2 ARM64 (t4g) với 4 GB RAM dùng chung với PostgreSQL và Redis, nên ứng dụng phải gọn bộ nhớ.

## Quyết định

- **Java 25 LTS**, bản phân phối **Amazon Corretto 25**. Ảnh Docker nền `amazoncorretto:25-al2023-headless` (ARM64).
- **Spring Boot 4.1** với **Spring Modulith 2.1**. Phiên bản thư viện ghim trong `pom.xml` (ADR-19).
- Bật virtual threads (`spring.threads.virtual.enabled=true`) cho request và kết nối SSE dài.
- Tham số JVM ở mức A: `-Xmx768m -XX:+UseCompactObjectHeaders -XX:+ExitOnOutOfMemoryError` (tab 8).
- Quy ước mã: record cho DTO, command, sự kiện, value object; sealed interface cho kết quả nhiều dạng; JSpecify `@NullMarked`; không dùng Lombok; thời gian lấy từ `Clock` tiêm vào (tab 9).

## Phương án đã xem xét

- **Node.js/TypeScript (NestJS):** cùng ngôn ngữ với giao diện. Nhưng chuỗi phụ thuộc npm dài và hay có sự cố bảo mật; ORM và outbox kém chuẩn hoá; không có công cụ kiểm ranh giới phân hệ tương đương Modulith.
- **.NET 10:** ổn định tương đương. Nhưng không có sẵn công cụ kiểm ranh giới phân hệ và outbox như Spring Modulith; hệ sinh thái PostGIS kém hơn.
- **Java 21 LTS với Spring Boot 3.x:** an toàn hơn về độ chín. Nhưng dòng 3.x hết hỗ trợ mã nguồn mở sớm hơn, và sẽ phải nâng cấp lớn ngay trong thời gian bảo hành.

## Hệ quả

- Spring Boot ra bản minor khoảng 6 tháng một lần, và mỗi bản có thời hạn hỗ trợ mã nguồn mở ngắn hơn Java LTS. Vì vậy kế hoạch bảo trì phải có việc nâng minor đều đặn. Dependabot mở PR, CI chạy đủ kiểm thử.
- Một số thư viện (jCasbin, Web Push, PDF) phải kiểm tương thích với Java 25 và Spring Boot 4 ở Đợt 0 (ADR-16, ADR-18, ADR-21).
- Không dùng tính năng preview của Java trong mã chính thức.

## Xem lại khi

- Spring Boot 4.2 có bản vá đầu tiên: nâng lên.
- Một thư viện bắt buộc không chạy được trên Java 25 / Spring Boot 4.

## Lịch sử

- 2026-11-25: tạo trong bộ đặc tả, trạng thái Đề xuất.
- 2026-11-26: công cụ build chốt là Maven (ADR-19), không ảnh hưởng ADR này.
- 2026-11-27: chủ dự án chốt, trạng thái Đã chốt.
