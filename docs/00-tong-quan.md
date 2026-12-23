# Bộ tài liệu phát triển – Hệ thống Quản lý & Điều phối Vận tải

2026-11-25 · Anh Duc

> Xuất từ Claude Docs (bản rev 16) ngày 2026-11-26. Các mục trong [đính chính đặc tả](dinh-chinh-dac-ta.md) đã được áp vào từng tab; chỗ nào thay đổi so với bản gốc có ghi mã `Đ-xx`. Quyết định kỹ thuật mới nằm ở [`adr/`](adr/).

## Cách dùng bộ tài liệu

Bộ tài liệu này, cùng [file đính chính](dinh-chinh-dac-ta.md), là căn cứ để lập trình giai đoạn 1 (40 chức năng, cộng các chức năng kéo lên ở Đ-46). Mỗi tab là một tài liệu, viết đủ chi tiết để người lập trình hoặc AI agent đọc là làm được mà không cần mở lại bản kế hoạch.

| Tab | Nội dung | Mở khi |
| --- | --- | --- |
| [1. Kiến trúc & công nghệ](01-kien-truc.md) | Công nghệ và phiên bản, sơ đồ thành phần, cấu trúc phân hệ, lộ trình mở rộng | Khởi tạo dự án, thêm thư viện, tách phân hệ |
| [2. Nghiệp vụ & mô hình miền](02-nghiep-vu.md) | Thuật ngữ Việt – Anh, thực thể, vòng đời trạng thái, quy tắc nghiệp vụ BR-xx | Viết logic nghiệp vụ, viết kiểm thử |
| [3. Cơ sở dữ liệu](03-co-so-du-lieu.md) | Quy ước, sơ đồ quan hệ, bảng chính, chia bảng, chỉ mục, thời hạn lưu | Viết migration, truy vấn báo cáo |
| [4. API & sự kiện](04-api-su-kien.md) | Quy ước REST, lỗi, phân trang, danh mục endpoint, sự kiện nghiệp vụ | Viết controller, sinh client cho web |
| [5. Ứng dụng tài xế & đồng bộ](05-ung-dung-tai-xe.md) | Kiến trúc PWA, lưu trên máy, giao thức đồng bộ, ảnh, vị trí, thông báo đẩy | Làm ứng dụng tài xế |
| [6. Tích hợp bên ngoài](06-tich-hop-ben-ngoai.md) | Thiết bị giám sát hành trình, tìm địa chỉ, nền bản đồ, Web Push, xuất file | Viết adapter |
| [7. Bảo mật & dữ liệu cá nhân](07-bao-mat.md) | Đăng nhập, phiên, danh sách quyền, nhật ký, yêu cầu theo Luật BVDLCN | Mọi thay đổi chạm tới quyền, dữ liệu cá nhân |
| [8. Hạ tầng & vận hành](08-ha-tang-van-hanh.md) | Môi trường, AWS, Docker, CI/CD, sao lưu – khôi phục, giám sát, chi phí | Dựng hạ tầng, triển khai, xử lý sự cố |
| [9. Quy chuẩn phát triển](09-quy-chuan-phat-trien.md) | Cấu trúc repo, quy ước mã, kiểm thử, Definition of Done, hướng dẫn cho AI agent | Hằng ngày |
| [10. Kế hoạch đợt & truy vết](10-ke-hoach-dot.md) | Nội dung 8 đợt, ánh xạ chức năng – phân hệ – API – kiểm thử | Lập kế hoạch đợt, nghiệm thu |
| [11. Nhật ký quyết định (ADR)](11-adr.md) | Các quyết định kiến trúc, lý do và phương án đã loại | Trước khi đổi một quyết định |

Tài liệu đi kèm: [báo cáo công nghệ](bao-cao-cong-nghe.md) (công nghệ cho từng chức năng), [đính chính đặc tả](dinh-chinh-dac-ta.md) (nhật ký các chỗ đã sửa), [`adr/`](adr/) (mỗi ADR một file, ADR-01…ADR-28; mục lục ở [tab 11](11-adr.md)), [kế hoạch cải tiến](improvement-plan/00-overview.md) và [quy trình làm việc](engineering/README.md) (chỉ sắp thứ tự việc; vênh với các tab thì các tab đúng). Mã Pxx trong các tab thuộc kế hoạch phase cũ, đã gỡ ngày 2026-12-22, còn trong lịch sử git.

### Quy ước chung

- **Mã định danh:** mã chức năng giữ nguyên theo kế hoạch (PLT-01, ORD-01…). Quy tắc nghiệp vụ dùng BR-xx, yêu cầu phi chức năng NFR-xx, quyết định kiến trúc ADR-xx. Commit, nhánh và kiểm thử đều ghi mã liên quan.
- **Ngôn ngữ:** tài liệu viết tiếng Việt; tên trong mã nguồn, bảng, API dùng tiếng Anh theo bảng thuật ngữ ở tab 2. Không tự đặt tên khác.
- **Hiệu lực:** đây là bản nháp đến mốc M1 (cuối tuần 3). Sau M1, mọi thay đổi phạm vi đi qua yêu cầu thay đổi; thay đổi quyết định kỹ thuật thì thêm ADR mới.
- **Dùng với AI agent:** từng tab đã xuất ra Markdown trong thư mục `docs/` của repo. File `AGENTS.md` ở gốc repo (nội dung ở tab 9) trỏ tới các file này. Mỗi task giao cho agent ghi rõ mã chức năng, mã BR và tiêu chí nghiệm thu.
- **Cập nhật:** cuối mỗi đợt, cập nhật các tab bị ảnh hưởng trong cùng pull request với mã nguồn.

## Phạm vi giai đoạn 1 và giả định thiết kế

Giai đoạn 1 xây 40 chức năng cho 5 vai trò (Quản trị, Điều phối, Kế toán – Đối soát, Ban giám đốc, Tài xế), gồm 4 thành phần: web điều phối, ứng dụng web cho tài xế (PWA), máy chủ API, kết nối thiết bị giám sát hành trình. Mô hình dữ liệu làm đầy đủ từ đầu; giao diện chỉ làm phần đang cần.

**Kéo lên từ giai đoạn 2 sau khảo sát (Đ-46):** đơn định kỳ ORD-06 (P21, đã có mã, Đ-53; chưa chạy trên `staging`); đường dẫn theo dõi cho khách TRK-04 và thông báo email cho khách PLT-07 (P22, đã có mã, Đ-54; chưa chạy trên `staging`, Zalo ZNS chờ Zalo OA); phần thu hồi vỏ pallet của MDM-09 (P25, đã có mã, Đ-50; chưa chạy trên `staging`). Ứng dụng tài xế lên kho ứng dụng sau bản phát hành đầu (ADR-27, P23).

**Không làm ở giai đoạn 1** (nhưng dữ liệu và cấu trúc phải sẵn sàng): các chức năng còn lại của giai đoạn 2, 8 chức năng giai đoạn 3; tính cước, phụ phí, chi phí chuyến, lương chuyến; hoá đơn điện tử, kết nối kế toán, thu hộ (COD); ứng dụng Android/iOS ở bản phát hành đầu; gửi SMS, WeChat (email theo ADR-28; Zalo ZNS chỉ khi khách có Official Account).

Các giả định dưới đây là mặc định khi thiết kế, đã cập nhật theo khảo sát khách hàng (Đ-46; chỗ khách chưa xác nhận bằng văn bản ghi "tạm"); cột cuối cho biết phải sửa gì nếu thực tế khác.

| Giả định | Mặc định trong thiết kế | Chốt ở | Nếu khác thì |
| --- | --- | --- | --- |
| Nhà cung cấp thiết bị giám sát hành trình có API lấy vị trí | Vietmap (khách đang dùng), hỏi vị trí định kỳ | M2 | Không có API: bản đồ chỉ hiện vị trí tại thao tác; cân nhắc ứng dụng Android/iOS |
| Quy mô | Thực tế: 7 xe, 7 tài xế, 1 điều phối, 12–20 chuyến/ngày (Đ-46). Thiết kế vẫn chịu được 20–30 xe, ≤ 300 chuyến/ngày | M1 | Gấp 5 lần vẫn chạy mức A; hơn nữa thì lên mức B |
| Tổ chức | 1 công ty, 1 chi nhánh, 1 bãi xe; vẫn có cột `company_id`, `branch_id`. Ca ngày 8h–20h, ca đêm 17h–2h | M1 | Nhiều chi nhánh: bật lọc theo chi nhánh (đã có sẵn cột) |
| Kỳ bảng kê | Theo tháng, xếp đơn theo ngày nghiệp vụ hoàn thành điểm giao cuối (tạm; đổi theo hợp đồng) | M1 | Quy tắc là cấu hình theo hợp đồng, không sửa mã (hỗ trợ tuần, nửa tháng, tháng có ngày cắt kỳ – Đ-14) |
| Mẫu bảng kê | Tối đa 2 mẫu | M3 | Mỗi mẫu thêm khoảng 2–3 ngày công |
| Hàng hoá | Mặc định nhập tổng kg, m³, số kiện; dòng hàng là tuỳ chọn theo khách | M1 | Không đổi mô hình, chỉ bật giao diện dòng hàng |
| Điện thoại tài xế | Android 10+ với Chrome, iOS 16.4+ với Safari | M2 | Máy không đạt thì công ty cấp máy |
| Dịch vụ tìm địa chỉ | Ưu tiên Vietmap khi chốt ADR-15; mã viết qua một interface | M1 | Chỉ đổi adapter |
| Nơi đặt dữ liệu | AWS Singapore (ap-southeast-1), tạm: không đưa dữ liệu thật lên khi khách chưa đồng ý bằng văn bản | M1 | Nếu bắt buộc đặt tại Việt Nam: đổi nhà cung cấp hạ tầng, phần mềm giữ nguyên nhờ Docker và PostgreSQL chuẩn |
| Hàng lạnh, niêm phong, vỏ/pallet | Chỉ kéo lên phần thu hồi vỏ pallet (BR-33); hàng lạnh, niêm phong để giai đoạn 2 | M1 | Đưa lên giai đoạn 1, đánh giá lại tiến độ |

## Công nghệ đã chọn

Hệ thống là một ứng dụng Java chia phân hệ (modular monolith) trên PostgreSQL, kèm hai giao diện React build thành file tĩnh dùng chung một API, chạy bằng Docker trên một máy chủ AWS. Tiêu chí chọn: phiên bản hỗ trợ dài hạn, hệ sinh thái lớn và ít bất ngờ, một người vận hành được, và khi cần mở rộng chỉ thay hạ tầng chứ không viết lại.

| Lớp | Lựa chọn | Phiên bản | Lý do chính |
| --- | --- | --- | --- |
| Ngôn ngữ máy chủ | Java (Amazon Corretto) | 25 LTS | Hỗ trợ miễn phí tới 10/2032; kiểu tĩnh chặt, ít lỗi thời gian chạy; chạy tốt trên máy ARM Graviton |
| Framework | Spring Boot + Spring Modulith | 4.1.x + 2.1.x | Chuẩn doanh nghiệp, vá bảo mật đều; Modulith kiểm tra ranh giới phân hệ và có sẵn outbox cho sự kiện |
| Build máy chủ (Đ-21) | Maven (một module, `./mvnw`) | theo Spring Boot | Mặc định của Spring; không dùng Gradle (ADR-19) |
| Phân quyền (Đ-20, Đ-23) | jCasbin, RBAC có miền; adapter tự viết trên `JdbcClient` + watcher Redis | ghim ở Đợt 0 | Quyền đổi có hiệu lực ngay trên mọi máy chủ (ADR-18, ADR-21, ADR-25) |
| Cơ sở dữ liệu | PostgreSQL + PostGIS | 18 + 3.6 | Cùng phiên bản với RDS nên chuyển mức A sang B không phải nâng cấp |
| Cache, tin giữa máy chủ (Đ-22) | Redis (không lưu xuống đĩa) | ghim ở Đợt 0 | Cache dùng chung; pub/sub cho watcher Casbin và SSE (ADR-20) |
| Truy cập dữ liệu | Spring Data JPA (ghi) + JdbcClient/SQL (báo cáo), Flyway | theo Spring Boot | JPA cho nghiệp vụ, SQL thuần cho truy vấn nặng; migration có phiên bản |
| Giao diện | TypeScript, React, Vite, Ant Design; SPA build tĩnh, Caddy phục vụ (Đ-21) | React 19, Vite 8, antd 6 | Một công nghệ cho cả web điều phối và ứng dụng tài xế; antd mạnh về bảng dữ liệu, có sẵn tiếng Việt |
| Ứng dụng tài xế | PWA: Workbox (vite-plugin-pwa), IndexedDB qua Dexie | bản ổn định | Chạy khi mất sóng, không qua kho ứng dụng |
| Bản đồ | MapLibre GL JS + file PMTiles Việt Nam (dữ liệu OpenStreetMap) đặt trên S3 | bản ổn định | Không phụ thuộc máy chủ bản đồ của OSM, chi phí gần bằng 0 |
| Hạ tầng | EC2 t4g.medium, Docker Compose, Caddy, Redis, S3, CloudWatch, SSM Parameter Store | – | Mức A trong kế hoạch, khoảng 60–75 USD/tháng (ước tính) |
| Sao lưu | pgBackRest (WAL lên S3) + snapshot EBS hằng ngày | 2.58+ | Đạt RPO 15 phút, RTO 4 giờ |
| CI/CD | GitHub Actions, ảnh Docker trên ECR | – | Kiểm thử và triển khai tự động, không cần máy CI riêng |

Hai điểm khác với cách hiểu thông thường cần lưu ý:

- **Nền bản đồ:** kế hoạch ghi "nền bản đồ OpenStreetMap", nghĩa là dùng *dữ liệu* OSM. Không dùng máy chủ tile.openstreetmap.org, vì [chính sách của OSM](https://operations.osmfoundation.org/policies/tiles/) cấm ứng dụng dùng nhiều nếu chưa xin phép. Thay vào đó, hệ thống tự lưu file [PMTiles](https://protomaps.com/) của Việt Nam trên S3 (chi tiết ở tab 6).
- **pgBackRest:** dự án từng bị lưu trữ vào 27/04/2026, sau đó được [một nhóm doanh nghiệp gồm AWS và Percona tài trợ duy trì lại](https://www.theregister.com/databases/2026/05/20/postgresql-backup-tool-gets-some-backup-of-its-own-after-sole-maintainer-sounds-alarm/5242822). Phương án thay thế nếu cần là WAL-G; cách sao lưu không đổi.

Lý do chi tiết và các phương án đã loại nằm ở tab 1, tab 11 và [báo cáo công nghệ](bao-cao-cong-nghe.md).

## Nguồn tham khảo

- Kế hoạch phát triển – Hệ thống Quản lý & Điều phối Vận tải (bản PDF 30 trang, căn cứ của bộ tài liệu này)
- [Spring Boot 4.1.0](https://spring.io/blog/2026/06/10/spring-boot-4/) · [Spring Modulith – Working with Application Events](https://docs.spring.io/spring-modulith/reference/2.0/events.html)
- [Amazon Corretto 25 GA](https://aws.amazon.com/about-aws/whats-new/2025/09/amazon-corretto-25-generally-available)
- [Amazon RDS for PostgreSQL 18.4, PostGIS 3.6.3](https://aws.amazon.com/about-aws/whats-new/2026/05/amazon-rds-postgresql/)
- [Vite 8.1](https://vite.dev/blog/announcing-vite8-1) · [React 19.3](https://react.dev/blog/2026/09/09/react-19-3) · [Ant Design changelog](https://ant.design/changelog)
- [OSM Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/) · [Protomaps](https://protomaps.com/)
