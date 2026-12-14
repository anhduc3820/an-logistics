# 11. Nhật ký quyết định kiến trúc (ADR)

28 quyết định dưới đây định hình hệ thống. Mỗi ADR là một file trong [`adr/`](adr/), viết theo cùng một mẫu: Bối cảnh, Quyết định, Phương án đã xem xét, Hệ quả, Xem lại khi, Lịch sử. Quy trình viết, các trạng thái và mẫu ở [`adr/README.md`](adr/README.md).

- **ADR-01 đến ADR-17** là bản gốc trong bộ đặc tả (2026-11-25): 13 quyết định chủ dự án đã chốt ngày 2026-11-27 (sớm hơn mốc M1, M2 dự kiến), 4 quyết định còn chờ thử nghiệm.
- **ADR-18 đến ADR-21** là quyết định của chủ dự án ngày 2026-11-26.
- **ADR-22, ADR-23** ghi lại hai quyết định kỹ thuật sinh ra từ rà soát đặc tả (Đ-24, Đ-25), trước đó chỉ có trong file đính chính.
- **ADR-24** sửa vòng phụ thuộc giữa phân hệ do nghe sự kiện (Đ-28), chủ dự án chọn ngày 2026-11-27.
- **ADR-25** thay thư viện adapter của ADR-21 bằng adapter tự viết, sau thử nghiệm ở P02 (Đ-32), chủ dự án duyệt ngày 2026-12-01.
- **ADR-26** sửa hai điểm của ADR-11 khi dựng hạ tầng ở P03 (Đ-33), chủ dự án duyệt ngày 2026-12-02.
- **ADR-27, ADR-28** sinh ra từ khảo sát khách hàng (Đ-46, Đ-47), ngày 2026-12-14.

Đổi một quyết định đã chốt thì thêm ADR mới thay thế, không viết lại ADR cũ, để giữ được lý do tại thời điểm quyết định. ADR cũ chỉ sửa dòng Trạng thái, thêm ghi chú `> Thay bởi …` tại đoạn bị thay và thêm một dòng Lịch sử.

## Mục lục

| Mã | Quyết định | Lý do chính | Phương án đã loại | Trạng thái | Xem lại khi |
| --- | --- | --- | --- | --- | --- |
| [ADR-01](adr/ADR-01-modular-monolith-spring-modulith.md) | Một ứng dụng chia 14 phân hệ (modular monolith), kiểm tra ranh giới bằng Spring Modulith | Một người phát triển và vận hành; vẫn tách được phân hệ khi cần | Microservices; một khối không chia phân hệ; Maven nhiều module | Đã chốt; một phần thay bởi ADR-24 | Một phân hệ cần scale riêng |
| [ADR-02](adr/ADR-02-java-25-spring-boot-4.md) | Java 25 LTS (Corretto) + Spring Boot 4.1 | Hỗ trợ tới 2032, vá bảo mật đều, hệ sinh thái ổn định | Node.js/NestJS; .NET 10; Java 21 + Boot 3.x | Đã chốt | Nâng lên Spring Boot 4.2 sau bản vá đầu tiên |
| [ADR-03](adr/ADR-03-postgresql-postgis-schema-theo-phan-he.md) | PostgreSQL 18 + PostGIS 3.6, mỗi phân hệ một schema | Cùng phiên bản với RDS; dữ liệu không gian; ranh giới rõ trong cơ sở dữ liệu | MySQL; một schema chung; mỗi phân hệ một cơ sở dữ liệu | Đã chốt | Tách một phân hệ thành dịch vụ riêng |
| [ADR-04](adr/ADR-04-outbox-su-kien-trong-postgresql.md) | Sự kiện nghiệp vụ qua outbox trong PostgreSQL (event publication registry), không dùng message broker | Không mất sự kiện, không thêm hệ thống phải vận hành | Kafka, RabbitMQ, SQS ngay từ đầu; gọi đồng bộ | Đã chốt; một phần thay bởi ADR-24 | Cần gửi sự kiện ra ngoài (webhook, SMS): thêm SQS |
| [ADR-05](adr/ADR-05-ung-dung-tai-xe-pwa-offline.md) | Ứng dụng tài xế là PWA, ghi trước trên IndexedDB, gửi sau | Không phí kho ứng dụng, một mã nguồn, chạy khi mất sóng | Ứng dụng Android/iOS; React Native, Flutter; web chỉ chạy khi có mạng | Đã chốt | Thực địa cho thấy PWA không ổn, hoặc GSHT không có API |
| [ADR-06](adr/ADR-06-su-kien-tai-xe-chi-ghi-them.md) | Thao tác tài xế là sự kiện chỉ ghi thêm, mã UUIDv7 do máy tạo, xử lý idempotent | Gửi lại không trùng; không mất việc tài xế đã làm; có lịch sử để phân tích | Cập nhật trạng thái trực tiếp; lần ghi sau thắng | Đã chốt | – |
| [ADR-07](adr/ADR-07-phien-cookie-spring-session-jdbc.md) | Phiên đăng nhập bằng cookie HttpOnly (Spring Session JDBC), không dùng JWT trong trình duyệt | Thu hồi phiên tức thì, không lộ token cho JavaScript | JWT trong localStorage; JWT trong cookie + refresh; phiên trong Redis | Đã chốt | Làm ứng dụng Android/iOS: thêm token cho client cài đặt |
| [ADR-08](adr/ADR-08-vi-tri-tu-thiet-bi-gsht.md) | Vị trí liên tục lấy từ API thiết bị giám sát hành trình; điện thoại chỉ ghi tại thao tác và khi ứng dụng đang mở | Thiết bị đã bắt buộc lắp; PWA không chạy nền | Theo dõi nền bằng điện thoại; mua thiết bị riêng | Chờ thử nghiệm, M2 | Kết quả thử API ở M2 |
| [ADR-09](adr/ADR-09-nen-ban-do-pmtiles-maplibre.md) | Nền bản đồ tự lưu dạng PMTiles trên S3, hiển thị bằng MapLibre | Miễn phí, không vi phạm chính sách máy chủ OSM, không phụ thuộc bên thứ ba | tile.openstreetmap.org; Google Maps làm nền; tự chạy máy chủ tile | Đã chốt | Bản đồ thiếu dữ liệu tới mức ảnh hưởng điều phối |
| [ADR-10](adr/ADR-10-mot-ec2-docker-compose-terraform.md) | Một máy EC2 t4g.medium chạy Docker Compose (mức A), hạ tầng khai báo bằng Terraform | Chi phí thấp nhất; dựng lại được trong 4 giờ | ECS Fargate, Kubernetes, RDS ngay từ đầu | Đã chốt | Sau 6–12 tháng hoặc khi bàn giao vận hành: lên mức B |
| [ADR-11](adr/ADR-11-sao-luu-pgbackrest.md) | Sao lưu bằng pgBackRest (WAL lên S3 ≤ 15 phút) + snapshot EBS | Đạt RPO 15 phút, RTO 4 giờ; dự án đã được tài trợ duy trì trở lại từ 05/2026 | Chỉ snapshot EBS (RPO 24 giờ); WAL-G (giữ làm dự phòng); `pg_dump` hằng đêm | Đã chốt; một phần thay bởi ADR-26 | pgBackRest ngừng duy trì lần nữa: chuyển WAL-G |
| [ADR-12](adr/ADR-12-cap-nhat-truc-tiep-bang-sse.md) | Cập nhật trực tiếp cho web điều phối bằng Server-Sent Events | Một chiều, qua HTTP thường, tự kết nối lại | WebSocket; hỏi lại định kỳ | Đã chốt; một phần thay bởi ADR-20 | Cần đẩy dữ liệu nhiều chiều |
| [ADR-13](adr/ADR-13-bang-ke-rieng-va-phien-ban-bat-bien.md) | Phân hệ đối soát giữ dòng bảng kê riêng và ảnh chụp bất biến mỗi lần chốt | Bảng kê đã gửi khách không đổi khi dữ liệu vận hành đổi; so sánh được phiên bản | Tính bảng kê trực tiếp từ đơn mỗi lần xem; view đọc bảng vận hành | Đã chốt | Có cổng khách hàng xem bảng kê (giai đoạn 3) |
| [ADR-14](adr/ADR-14-khoa-chinh-uuidv7.md) | Khoá chính UUIDv7 sinh ở ứng dụng, mã hiển thị riêng | Có thứ tự thời gian, tạo được khi mất sóng, không lộ số lượng | Số tự tăng; UUIDv4; ULID | Đã chốt | – |
| [ADR-15](adr/ADR-15-tim-dia-chi-qua-may-chu.md) | Tìm địa chỉ qua máy chủ, sau interface; nhà cung cấp chọn bằng thử 50 địa chỉ thật | Giữ khoá API, đổi được nhà cung cấp | Gọi trực tiếp từ trình duyệt; tự dựng Nominatim | Chờ thử nghiệm, M1 | Kết quả so sánh Google Maps, Vietmap, Goong |
| [ADR-16](adr/ADR-16-thu-vien-web-push.md) | Thư viện Web Push cho Java | Thư viện nhỏ, cần kiểm tra tình trạng bảo trì lúc chọn | Tự cài RFC 8291; FCM, OneSignal | Chờ thử nghiệm, Đợt 0 | Chọn giữa `dev.blanke.webpush` và `zerodep-web-push-java` |
| [ADR-17](adr/ADR-17-xuat-pdf.md) | Cách xuất PDF bảng kê và giấy vận tải (Đ-18) | Phụ thuộc mẫu bảng kê khách duyệt | Gotenberg (cần ADR hạ tầng); JasperReports; in từ trình duyệt | Đã chốt: openhtmltopdf (2026-12-10) | Đã chốt |
| [ADR-18](adr/ADR-18-phan-quyen-jcasbin.md) | Phân quyền bằng jCasbin (RBAC có miền `company_id`) thay cho `@PreAuthorize`; Spring Security chỉ lo xác thực | Đổi quyền có hiệu lực ngay; có miền cho nhiều công ty; chính sách kiểm thử độc lập được | `@PreAuthorize` + `hasAuthority`; Casbin theo đường dẫn HTTP; OPA, OpenFGA, Cerbos | Đã chốt; một phần thay bởi ADR-21, ADR-23 | Cần phân quyền theo thuộc tính cho người dùng bên ngoài (giai đoạn 3) |
| [ADR-19](adr/ADR-19-maven-va-giao-dien-tinh.md) | Máy chủ build bằng Maven (một module); giao diện là SPA React build tĩnh, Caddy phục vụ | Spring Boot thuần, cấu hình build dễ đọc; deploy giao diện không cần khởi động lại ứng dụng | Gradle (Kotlin DSL); Maven nhiều module; nhúng giao diện vào JAR; Next.js | Đã chốt | Tách một phân hệ thành dịch vụ riêng |
| [ADR-20](adr/ADR-20-redis-cache-va-kenh-tin.md) | Redis làm cache chính và kênh tin giữa các máy chủ; không giữ dữ liệu cần bền | Cache dùng chung cho mọi máy chủ; một kênh tin cho watcher Casbin và SSE | Caffeine + `LISTEN/NOTIFY`; Redis giữ cả phiên; cache hai tầng | Đã chốt | Redis thường xuyên chạm `maxmemory`; cần dùng Redis cho dữ liệu bền |
| [ADR-21](adr/ADR-21-casbin-jdbc-va-watcher-redis.md) | Casbin lưu chính sách bằng JDBC adapter (`identity.casbin_rule`), đồng bộ qua watcher Redis kèm so phiên bản 60 giây | Một nguồn dữ liệu cho gán quyền, ghi cùng giao dịch với nhật ký; quyền đúng trên mọi máy chủ kể cả khi mất tin Redis | Adapter chỉ đọc từ bảng `identity`; đồng bộ hai bảng; autoSave; watcher dùng client Redis riêng | Đã chốt; một phần thay bởi ADR-25 | Chính sách vượt vài chục nghìn dòng |
| [ADR-22](adr/ADR-22-du-lieu-xuyen-phan-he-qua-su-kien.md) | Dữ liệu xuyên phân hệ: chép lúc xảy ra hoặc mang theo sự kiện, theo bảng phụ thuộc ở tab 1 | Giữ ranh giới phân hệ mà vẫn đủ dữ liệu; bảng kê không phụ thuộc dữ liệu sống | Thêm chiều gọi; view chung xuyên schema; sự kiện chỉ mang ID | Đã chốt (Đ-07, Đ-24) | Số chỗ phải chép dữ liệu tăng nhanh |
| [ADR-23](adr/ADR-23-bon-danh-dau-quyen-use-case.md) | Bốn đánh dấu quyền cho use case; `SYSTEM` không phải vai trò Casbin | Phủ đủ endpoint công khai, chỉ cần đăng nhập, một trong nhiều quyền; ma trận quyền gọn | Hai đánh dấu như ADR-18; `SYSTEM` là vai trò Casbin | Đã chốt (Đ-25) | Có loại truy cập mới cho người dùng bên ngoài |
| [ADR-24](adr/ADR-24-hop-dong-su-kien-trong-shared.md) | Sự kiện giữa phân hệ là record thuần trong `shared.events.<phân hệ phát>` | Nghe sự kiện cũng là phụ thuộc trong Modulith; tránh 18 vòng phụ thuộc mà vẫn giữ bảng gọi trực tiếp | Phân hệ `contracts` riêng; đổi chiều từng luồng; lọc lỗi khi verify | Đã chốt (Đ-28) | `shared.events` quá lớn hoặc hay bị sửa nhầm |
| [ADR-25](adr/ADR-25-casbin-adapter-tu-viet-jdbcclient.md) | Đọc, ghi `identity.casbin_rule` bằng adapter tự viết trên `JdbcClient` | Adapter của thư viện tự `commit()`, không ghi được cùng giao dịch với nhật ký | `jdbc-adapter` qua `TransactionAwareDataSourceProxy`; kế thừa và vá thư viện | Đã chốt (Đ-32) | Thư viện không còn tự giữ kết nối và tự `commit()` |
| [ADR-26](adr/ADR-26-giu-wal-theo-ban-full-va-snapshot-truoc-trien-khai.md) | Giữ WAL theo 2 bản full (7–14 ngày); snapshot trước triển khai do quy trình triển khai chụp và dọn | pgBackRest hết hạn WAL theo bản full; DLM không chụp theo yêu cầu | Giữ 3 bản full; xoá WAL bằng vòng đời S3 | Đã chốt (Đ-33) | Cần khôi phục theo thời điểm dài hơn 7 ngày |
| [ADR-27](adr/ADR-27-phat-hanh-pwa-truoc-kho-ung-dung-sau.md) | Phát hành đầu bằng PWA, sau đó đóng gói chính PWA lên kho ứng dụng | Một mã nguồn, không lùi ngày dùng | Lên kho ngay; React Native/Flutter; TWA cả hai nền tảng | Đã chốt (tạm) | Khách không chấp nhận bản đầu không có trên kho |
| [ADR-28](adr/ADR-28-thong-bao-ra-ngoai-email-zalo-zns.md) | Thông báo cho khách qua SES, Zalo ZNS sau `OutboundMessageSender`; `notification` được gọi `tracking` | Rẻ, đủ cho 3 khách | SMTP công ty; WeChat; vị trí qua outbox | Đã chốt (tạm) | Cần gửi người nhận hàng hoặc WeChat |

## Quan hệ giữa các ADR

| ADR | Bị thay một phần / bổ sung bởi | Nội dung |
| --- | --- | --- |
| ADR-01 | ADR-19, ADR-22, ADR-24 | Giữ Modulith với Maven một module; quy tắc lấy dữ liệu xuyên phân hệ; sự kiện chuyển vào `shared.events` |
| ADR-04 | ADR-20, ADR-22, ADR-24 | Redis pub/sub chỉ chở tin gợi ý, không thay outbox; sự kiện mang đủ dữ liệu; record sự kiện nằm trong `shared.events` |
| ADR-10 | ADR-19, ADR-20 | Caddy phục vụ SPA tĩnh; thêm container Redis |
| ADR-11 | ADR-26 | Thời gian giữ WAL; công cụ chụp snapshot trước triển khai |
| ADR-12 | ADR-20 | Chia sẻ tin SSE qua Redis pub/sub từ mức A, thay `LISTEN/NOTIFY` |
| ADR-13 | ADR-22 | Sự kiện cho `settlement` mang đủ dữ liệu dựng dòng bảng kê |
| ADR-18 | ADR-21, ADR-23 | Nơi lưu và nạp lại chính sách; bốn đánh dấu, `SYSTEM` |
| ADR-21 | ADR-25 | Adapter đọc, ghi `casbin_rule` |
| ADR-05 | ADR-27 | Thêm vỏ native đưa lên kho ở đợt sau |

## Việc còn mở

| ADR | Việc | Khi nào |
| --- | --- | --- |
| ADR-15 | Thử 50 địa chỉ thật trên Google Maps, Vietmap, Goong | M1 |
| ADR-08 | Thử API của nhà cung cấp thiết bị giám sát hành trình | Tuần 2–4, kết luận M2 |
| ADR-05 | Thử PWA trên thiết bị thật (quyết định đã chốt; không đạt thì xem lại ADR-05) | Tuần 2–4 |
| ADR-16 | Chọn thư viện Web Push | Đợt 0 |
