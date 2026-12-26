# 1. Kiến trúc & công nghệ

Hệ thống là **một ứng dụng Spring Boot chia 14 phân hệ** (Đ-01), dùng chung một cơ sở dữ liệu PostgreSQL và phục vụ hai giao diện React (build thành file tĩnh) qua cùng một API. Các phân hệ chỉ gọi nhau qua giao diện công khai hoặc sự kiện, nên khi cần có thể tách một phân hệ ra chạy riêng mà không viết lại nghiệp vụ.

*Sơ đồ thành phần · mức hạ tầng A*

```mermaid
flowchart TB
  office["Điều phối · Kế toán · Ban giám đốc<br/>trình duyệt máy tính"]
  driver["Tài xế<br/>điện thoại · ứng dụng web (PWA)"]
  subgraph ec2["Máy chủ EC2 t4g.medium (Docker Compose)"]
    caddy["Caddy<br/>HTTPS; phục vụ hai SPA tĩnh; /api/*, /p/*, /t/* → ứng dụng"]
    app["Ứng dụng Spring Boot (Java 25)<br/>API REST /api/v1 · 14 phân hệ, ranh giới kiểm bằng Modulith<br/>outbox sự kiện trong PostgreSQL · việc nền"]
    db["PostgreSQL 18 + PostGIS<br/>dữ liệu, phiên, sự kiện, khoá việc, chính sách quyền"]
    redis["Redis<br/>cache, kênh tin giữa máy chủ"]
    bak["pgBackRest<br/>đẩy WAL ≤ 15 phút"]
  end
  ext["Dịch vụ bên ngoài<br/>API thiết bị GSHT · tìm địa chỉ · Web Push"]
  s3["Amazon S3<br/>ảnh, chữ ký, file xuất · PMTiles · bản sao lưu WAL"]
  office --> caddy
  driver --> caddy
  caddy --> app
  app --> db
  app --> redis
  db --> bak
  app --> ext
  app --> s3
  bak --> s3
  driver -. "ảnh qua URL ký sẵn" .-> s3
  office -. "file bản đồ" .-> s3
```

Mọi yêu cầu đi qua Caddy tới một ứng dụng duy nhất; riêng ảnh chụp được điện thoại tải thẳng lên S3 bằng URL ký sẵn, và trình duyệt đọc file bản đồ trực tiếp từ S3.

## Nguyên tắc kiến trúc

1. **Một đơn vị triển khai, nhiều phân hệ.** Một file JAR, một container. Ranh giới phân hệ được kiểm tra tự động bằng Spring Modulith (`ApplicationModules.verify()`) trong mỗi lần build; vi phạm là build lỗi.
2. **Nghiệp vụ và kiểm tra nằm ở máy chủ.** Giao diện chỉ hiển thị và gợi ý. Mọi ràng buộc (tải trọng, giấy tờ, hạng bằng, kỳ đã chốt, quyền) được kiểm tra lại ở API.
3. **Không chia sẻ bảng giữa phân hệ.** Mỗi bảng thuộc đúng một phân hệ. Phân hệ khác tham chiếu bằng ID, không dùng quan hệ JPA xuyên phân hệ, không JOIN vào bảng của phân hệ khác (ngoại lệ duy nhất: phân hệ báo cáo đọc qua view chỉ đọc). Phân hệ cần dữ liệu của phân hệ mà nó không được gọi thì dữ liệu đó được **chép vào lúc xảy ra** hoặc **mang theo sự kiện** (ADR-22, Đ-24).
4. **Ghi sự kiện cùng giao dịch.** Sự kiện nghiệp vụ được lưu vào bảng `event_publication` trong cùng giao dịch với thay đổi dữ liệu (outbox của Spring Modulith), sau đó mới phát cho nơi nhận. Không mất sự kiện khi máy chủ khởi động lại.
5. **Dữ liệu từ tài xế chỉ ghi thêm.** Thao tác của tài xế là sự kiện bất biến có mã do máy tạo; trạng thái điểm dừng và chuyến được tính từ các sự kiện đó.
6. **Không trạng thái trong tiến trình ứng dụng.** Phiên đăng nhập, khoá việc định kỳ, sự kiện, bộ đếm giới hạn gọi và chính sách phân quyền đều nằm trong PostgreSQL; file nằm trên S3. Cache và tin giữa các máy chủ đi qua Redis; Redis không lưu xuống đĩa và có thể xoá bất cứ lúc nào mà không làm sai dữ liệu (Đ-22). Nhờ vậy chạy thêm máy chủ ứng dụng là việc cấu hình.
7. **Mọi thứ bên ngoài đi qua adapter.** Thiết bị giám sát hành trình, tìm địa chỉ, Web Push, lưu file đều có interface riêng và bản giả lập cho kiểm thử.
8. **Cấu hình qua biến môi trường, tham số nghiệp vụ qua bảng cài đặt.** Không viết cứng bán kính, ngưỡng, khung giờ trong mã.

## Danh sách phân hệ

Tên phân hệ là tên package gốc `vn.anlogistics.tms.<tên>`. Cột cuối là các phân hệ được phép gọi trực tiếp; ngoài danh sách đó thì chỉ giao tiếp qua sự kiện. Cột này đã sửa theo rà soát chéo ở Đ-24; thêm một chiều gọi mới là thay đổi kiến trúc, cần ADR (ADR-22). Các chiều gọi này tạo thành đồ thị không có vòng; nghe sự kiện không thêm cạnh vào đồ thị vì sự kiện nằm trong `shared.events` (ADR-24).

| Phân hệ | Trách nhiệm | Chức năng | Được gọi trực tiếp |
| --- | --- | --- | --- |
| `shared` | Kiểu dùng chung: ID, thời gian, lỗi, ngữ cảnh công ty, lưu file, đánh dấu quyền, việc xuất file; sự kiện giữa phân hệ `shared.events.*` (ADR-24) | – | (mọi phân hệ dùng; `shared` không gọi phân hệ nào) |
| `settings` | Tham số vận hành, danh mục lý do | PLT-05 | `shared` (mọi phân hệ được gọi `settings` để đọc) |
| `identity` | Tài khoản, đăng nhập, phiên theo thiết bị, vai trò và quyền (Casbin), đồng ý xử lý dữ liệu vị trí | PLT-01, PLT-02, PLT-06 | `shared`, `settings` |
| `audit` | Nhật ký thao tác chỉ ghi thêm | PLT-04 | `shared`, `settings` |
| `notification` | Thông báo đẩy, danh sách thông báo trong ứng dụng; thông báo cho khách và trang theo dõi `/t/` (Đ-47) | PLT-03, PLT-07, TRK-04 | `identity`, `tracking` (chỉ đọc vị trí mới nhất, ADR-28), `settings` |
| `masterdata` | Loại xe, khách hàng, bên gửi/nhận, hợp đồng, địa điểm, nhà xe thuê ngoài | MDM-01, MDM-04–MDM-07, MDM-09 (một phần) | `settings` |
| `fleet` | Xe, tài xế, giấy tờ và hạn, ngày nghỉ, trạng thái sẵn sàng, nhắc hạn | MDM-02, MDM-03, FLM-01 | `masterdata`, `settings`, `identity` (chỉ đọc, Đ-14) |
| `order` | Đơn, điểm lấy/giao, dòng hàng, tách đơn, huỷ, hẹn lại, giao thất bại | ORD-01–ORD-06 | `masterdata`, `settings` |
| `dispatch` | Chuyến, điểm dừng, gán xe có ràng buộc, chuyến xe thuê ngoài, việc cần xử lý, sửa số liệu, leo thang SOS | DSP-01–DSP-05 | `order`, `fleet`, `masterdata`, `settings` |
| `execution` | Nhận và xử lý sự kiện từ tài xế (và nhập bù): ca, mốc giờ, bằng chứng, ngoại lệ, km, sự cố, đồng bộ, dữ kiện phát sinh; các endpoint `/driver/*` trừ đồng ý và đăng ký thông báo | DSP-06, DRV-01, DRV-02, DRV-04–DRV-09 (DRV-03 chỉ ở giao diện, Đ-27) | `dispatch`, `settings` |
| `tracking` | Điểm vị trí, bản đồ đội xe, kết nối thiết bị giám sát hành trình, đo quãng đường chuyến | TRK-01, TRK-02 | `fleet`, `settings` |
| `documents` | Trạng thái chứng từ gốc theo đơn | DOC-01 | `order`, `settings` |
| `settlement` | Kỳ đối soát, bảng kê, chốt kỳ có phiên bản, xuất file, đường dẫn ảnh `/p/` | RPT-01, RPT-02 | `masterdata`, `settings` |
| `reporting` | Báo cáo vận hành và chỉ số, chỉ đọc; kiểm tra nhất quán, phát `ConsistencyIssueFound` (Đ-74) | RPT-03 | (đọc view) |

Phân hệ `settlement` không gọi `order`, `dispatch` hay `execution`. Nó tự giữ bản sao dòng bảng kê, cập nhật từ các sự kiện `OrderCompleted`, `StopTaskCompleted`, `TripCompleted`, `BillableFactsRecorded`, `CorrectionApplied` (Đ-08). Các sự kiện này mang đủ dữ liệu để dựng dòng bảng kê (Đ-07). Nhờ vậy bảng kê đã chốt không bị ảnh hưởng khi dữ liệu vận hành thay đổi.

## Cấu trúc bên trong một phân hệ

```
vn/anlogistics/tms/dispatch/
  DispatchApi.java            // giao diện công khai duy nhất cho phân hệ khác
  web/                        // controller REST, DTO, kiểm tra đầu vào
  application/                // use case: một lớp một hành động, mở giao dịch
  domain/                     // thực thể, value object, máy trạng thái, quy tắc BR-xx
  infrastructure/             // repository JPA, truy vấn SQL, adapter

vn/anlogistics/tms/shared/events/dispatch/
  TripDispatched.java         // sự kiện dispatch phát cho phân hệ khác (record thuần, ADR-24)
```

- Chỉ `DispatchApi` là công khai; mọi thứ khác đặt `package-private` hoặc nằm trong package con (Modulith coi là nội bộ).
- Sự kiện đi giữa phân hệ nằm trong `shared.events.<phân hệ phát>`, không nằm trong phân hệ phát. Bên nghe chỉ phụ thuộc `shared`, nên nghe sự kiện không tạo vòng phụ thuộc giữa phân hệ (Modulith cấm vòng). Chỉ phân hệ chủ được tạo và phát sự kiện của mình; ArchUnit kiểm (ADR-24, Đ-28).
- Quy tắc nghiệp vụ nằm trong `domain/`, không phụ thuộc Spring, kiểm thử được bằng unit test thuần.
- Use case nhận command, kiểm tra quyền, nạp aggregate, gọi phương thức nghiệp vụ, lưu, phát sự kiện, ghi nhật ký. Một use case là một giao dịch. Mỗi use case có đúng một đánh dấu quyền: `@RequiresPermission`, `@AuthenticatedOnly`, `@PublicEndpoint` hoặc `@SystemOnly` (ADR-23, Đ-25; quyền do jCasbin quyết định, ADR-18).
- Aggregate có cột `version` để khoá lạc quan: hai người sửa cùng lúc thì người sau nhận lỗi 409, không ghi đè.
- Lập, sửa, gán và gửi chuyến còn khoá các đơn (`OrderApi.lockForPlanning`), xe, rơ-moóc và tài xế liên quan tới hết giao dịch. Chuyển chuyến khoá các đơn của việc được chuyển (Đ-65). Thứ tự khoá ở mọi nơi: chuyến, rồi đơn theo mã, rồi xe và tài xế theo mã. Đợi quá 5 giây thì trả 503.

## Việc chạy nền

Tất cả chạy trong cùng tiến trình ứng dụng, dùng `@Scheduled` kèm ShedLock (khoá trong PostgreSQL) để khi có nhiều máy chủ thì mỗi việc chỉ chạy một nơi. Chu kỳ là tham số cấu hình. Việc nền chạy dưới `Actor.system()` và chỉ gọi use case `@SystemOnly` (Đ-25).

| Việc | Chu kỳ mặc định | Phân hệ |
| --- | --- | --- |
| Lấy vị trí từ API thiết bị giám sát hành trình | 30 giây (theo chu kỳ dữ liệu của nhà cung cấp, chốt ở M2) | tracking |
| Phát lại sự kiện thất bại hoặc bị treo | 1 phút | shared (Modulith) |
| Cảnh báo chuyến chưa được xem, chưa nhận, chưa chạy, hoặc sắp trễ khung giờ (BR-29) | 1 phút | dispatch |
| Leo thang SOS chưa có người nhận (Đ-19) | 1 phút | dispatch |
| So phiên bản chính sách phân quyền, nạp lại nếu lệch (Đ-23). Chạy trên **mọi** máy chủ, không ShedLock, vì mỗi máy giữ bản chính sách riêng trong bộ nhớ (Đ-32) | 60 giây | identity |
| Nhắc hạn giấy tờ 30/15/7 ngày | Hằng ngày 06:00 | fleet |
| Tạo trước phân vùng tháng cho bảng vị trí và bảng toạ độ tại thao tác (qua hàm `SECURITY DEFINER`, Đ-09, Đ-29) | Hằng ngày 02:00 (tạo trước 2 tháng) | tracking, execution |
| Xoá dữ liệu quá hạn lưu (vị trí > 12 tháng; ảnh và toạ độ tại thao tác > 24 tháng, Đ-29); dọn bảng kỹ thuật: khoá chống gửi trùng > 24 giờ, `event_publication` hoàn tất và `processed_events` > 30 ngày (Đ-31), mẫu phản hồi GSHT > 7 ngày, việc xuất file > 7 ngày, `user_sessions` > 90 ngày, đường dẫn ảnh hết hạn (Đ-09) | Hằng ngày 03:00 | tracking, shared, identity, settlement, notification (Đ-47), execution (Đ-51) |
| Kiểm tra nhất quán giữa các phân hệ, không tự sửa (tab 3 § View kiểm tra nhất quán) | Hằng ngày 04:30 | reporting |
| Xoá phiên đăng nhập hết hạn | Hằng giờ | identity |
| Sinh đơn định kỳ (BR-31, BR-32; Đ-49, Đ-53) | Hằng giờ | order |

## Ngân sách bộ nhớ trên máy chủ mức A

Máy t4g.medium có 4 GB RAM (hệ điều hành thấy khoảng 3,8 GB dùng được), chạy cả ứng dụng, PostgreSQL và Redis. Các thành phần dưới đây cộng lại khoảng 3,15 GB, để lại khoảng 0,65 GB dự phòng (Đ-22).

| Thành phần | Cấu hình | Bộ nhớ |
| --- | --- | --- |
| Hệ điều hành, Docker, CloudWatch agent | Amazon Linux 2023 | ~0,5 GB |
| PostgreSQL | `shared_buffers=1GB`, `work_mem=16MB`, `max_connections=50` | ~1,3 GB |
| Ứng dụng Java | `-Xmx768m`, `-XX:+UseCompactObjectHeaders`, virtual threads bật | ~1,1 GB |
| Redis | `maxmemory 128mb`, `allkeys-lru`, không lưu xuống đĩa | ~0,15 GB |
| Caddy | Phục vụ file tĩnh và HTTPS | ~0,05 GB |
| pgBackRest | Đẩy WAL lên S3 | ~0,05 GB |

Khi bộ nhớ thường xuyên trên 85% hoặc cơ sở dữ liệu vượt 20 GB, chuyển sang mức B (PostgreSQL lên RDS).

## Lộ trình mở rộng kỹ thuật

| Dấu hiệu | Việc cần làm | Sửa mã nguồn? |
| --- | --- | --- |
| Cần giảm công quản trị cơ sở dữ liệu, hoặc sau 6–12 tháng | Khôi phục bản sao lưu lên RDS PostgreSQL 18, đổi `DB_URL` (mức B) | Không |
| Cần dự phòng cao, mở cho khách bên ngoài | RDS Multi-AZ, 2 máy chủ ứng dụng sau ALB, Redis chuyển sang Amazon ElastiCache (mức C) | Không; đổi `DB_URL`, `REDIS_URL`. Cache, tin SSE và watcher Casbin đã đi qua Redis từ mức A |
| Nhiều nơi nhận sự kiện ngoài hệ thống (SMS, webhook) | Bật externalization của Spring Modulith sang Amazon SQS | Thêm cấu hình và annotation `@Externalized` |
| Báo cáo nặng làm chậm thao tác | Thêm bản sao đọc, trỏ phân hệ `reporting` sang đó | Thêm một DataSource |
| Lượng vị trí tăng mạnh (hơn vài trăm xe) | Tách `tracking` thành dịch vụ riêng, nhận sự kiện qua SQS | Có, giới hạn trong một phân hệ |
| Nhiều công ty dùng chung (PTN-01) | Bật Row-Level Security theo `company_id`; Casbin đã dùng `company_id` làm miền | Thêm chính sách RLS và chính sách Casbin theo công ty, không đổi bảng |
| Cần ứng dụng Android/iOS | Thêm kiểu xác thực bằng token cho client cài đặt; dùng lại API tài xế | Thêm endpoint xác thực |

## Các phương án đã cân nhắc

| Phương án | Lý do không chọn |
| --- | --- |
| Node.js/TypeScript (NestJS) cho máy chủ | Một ngôn ngữ cho cả hai phía là lợi thế, nhưng chuỗi phụ thuộc npm dài và hay có sự cố bảo mật; ORM và công cụ outbox kém chuẩn hóa hơn |
| .NET 10 | Tương đương về độ ổn định; không có công cụ kiểm tra ranh giới phân hệ và outbox sẵn như Spring Modulith |
| Microservices từ đầu | Một người không vận hành nổi; chi phí hạ tầng tăng nhiều lần; chưa có nhu cầu scale riêng phần nào |
| Kafka hoặc RabbitMQ | Thêm một hệ thống phải vận hành; outbox trong PostgreSQL đủ cho quy mô này, sau có thể đẩy sang SQS |
| Firebase / Supabase | Phụ thuộc nhà cung cấp, khó đặt quy tắc nghiệp vụ phức tạp ở máy chủ, khó kiểm soát dữ liệu cá nhân |
| ECS Fargate / Kubernetes | Chi phí và độ phức tạp cao hơn nhiều so với một máy EC2 chạy Docker Compose; cân nhắc lại khi lên mức C |

Công nghệ cho từng tầng và từng chức năng: xem [báo cáo công nghệ](bao-cao-cong-nghe.md).
