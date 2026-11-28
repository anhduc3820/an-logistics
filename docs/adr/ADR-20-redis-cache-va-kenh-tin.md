# ADR-20: Redis làm cache chính và kênh tin giữa các máy chủ

- **Ngày:** 2026-11-26
- **Trạng thái:** Đã chốt
- **Thay thế:** một phần **ADR-12** (chia sẻ tin SSE giữa máy chủ: Redis pub/sub thay `LISTEN/NOTIFY`); Caffeine trong báo cáo công nghệ bản trước
- **Liên quan:** ADR-04 (outbox vẫn là kênh sự kiện nghiệp vụ), ADR-07 (phiên ở PostgreSQL), ADR-10, ADR-11, ADR-15 (cache `geocode`), ADR-21 · Đ-22 · tab 1, tab 8

## Bối cảnh

Đặc tả để mọi trạng thái trong PostgreSQL và không có tầng cache dùng chung. Báo cáo công nghệ trước đó chọn Caffeine (cache trong từng tiến trình) và `LISTEN/NOTIFY` của PostgreSQL để báo tin giữa các máy chủ khi lên mức C. Chủ dự án cho phép dùng **Redis làm công nghệ cache chính**, và muốn Casbin chia sẻ thay đổi chính sách qua Redis để khi chạy nhiều máy chủ thì quyền vẫn đúng.

Ràng buộc:
- Một người vận hành.
- Ngân sách bộ nhớ của t4g.medium (4 GB, đang chừa khoảng 0,8 GB).
- Mất Redis thì hệ thống không được sai dữ liệu.
- Không lưu dữ liệu cá nhân ngoài nơi đã kiểm soát.

## Quyết định

Redis có **hai vai trò**:
1. **Cache chính** qua Spring Cache (`@Cacheable`, `@CacheEvict`) với `RedisCacheManager`. Client là Lettuce (Spring Data Redis).
2. **Kênh tin giữa các máy chủ** (pub/sub) cho:
   - watcher của Casbin (ADR-21);
   - phát tin SSE tới máy chủ đang giữ kết nối của người dùng. Dùng ngay từ mức A (một máy nhưng chạy cùng đường mã), để lên mức C không phải sửa mã. Việc này thay cho `LISTEN/NOTIFY` đã dự kiến ở tab 4.

Redis **không** giữ dữ liệu cần bền. Những thứ sau vẫn ở PostgreSQL:
- phiên đăng nhập (Spring Session JDBC);
- khoá việc nền (ShedLock);
- outbox sự kiện (Modulith);
- bộ đếm giới hạn gọi (Bucket4j);
- khoá chống gửi trùng;
- chính sách phân quyền.

Lý do: phiên tài xế kéo dài 30 ngày và tài xế có thể đang mất sóng, nên phải còn nguyên khi Redis khởi động lại. Thu hồi phiên và giới hạn đăng nhập là kiểm soát bảo mật, không được phụ thuộc vào một bộ nhớ đệm.

**Cấu hình:**

Mức A:
- Container `redis` trong Docker Compose, chỉ trên mạng nội bộ Docker (không mở cổng), `requirepass` lấy từ SSM.
- `maxmemory 128mb`, `maxmemory-policy allkeys-lru`.
- Tắt lưu xuống đĩa (`save ""`, `appendonly no`), vì Redis chỉ làm cache.

Mức C: Amazon ElastiCache (engine Valkey hoặc Redis OSS, tương thích giao thức), một node chính và một bản sao. Chỉ đổi `REDIS_URL`.

**Khi Redis lỗi:**
- `CacheErrorHandler` ghi log và số đo rồi đọc thẳng PostgreSQL.
- Health indicator của Redis không làm ứng dụng chuyển sang DOWN.
- CloudWatch cảnh báo khi Redis lỗi quá 5 phút.
- Casbin có cơ chế bù khi mất tin (ADR-21).

**Quy tắc cache:**
- Không cache dữ liệu cá nhân (họ tên, số điện thoại, vị trí tài xế).
- Không cache dữ liệu thay đổi liên tục (bảng điều phối, vị trí xe).
- Khoá cache có dạng `tms:{env}:cache:{tên}::{companyId}:{khoá}`. Danh mục toàn hệ thống (quy tắc hạng GPLX) dùng `global` thay cho `companyId`.
- `transactionAware()`: xoá cache sau khi giao dịch commit.

Về giấy phép: Redis 8 phát hành theo nhiều giấy phép, trong đó có AGPLv3; Valkey là bản tách theo BSD. Dùng nguyên bản server để làm cache nội bộ không gây nghĩa vụ công bố mã nguồn. Chọn ảnh Docker cụ thể (`redis` hay `valkey`) ở Đợt 0. Mã ứng dụng chỉ dùng giao thức Redis nên đổi qua lại được.

## Phương án đã xem xét

- **Caffeine trong từng tiến trình + `LISTEN/NOTIFY`** (báo cáo cũ): không thêm container. Nhưng mỗi máy chủ một bản cache, phải tự xoá chéo; chủ dự án muốn dùng Redis.
- **Redis giữ cả phiên và giới hạn gọi:** nhanh hơn. Nhưng mất Redis là đăng xuất toàn bộ tài xế và mở khoá giới hạn đăng nhập; phải bật lưu xuống đĩa và sao lưu Redis, tăng việc vận hành.
- **Cache hai tầng (Caffeine + Redis):** độ trễ đọc thấp nhất, nhưng phức tạp hơn nhiều so với lợi ích ở quy mô 15 người dùng web và 60 tài xế.

## Hệ quả

- Thêm một container ở mức A. Bộ nhớ dự phòng còn khoảng 0,65 GB; sửa bảng ngân sách bộ nhớ ở tab 1 (Đ-22).
- Thêm `REDIS_URL` và mật khẩu Redis vào SSM. Thêm cảnh báo "Redis lỗi > 5 phút" ở tab 8.
- Kiểm thử tích hợp dùng thêm container Redis (Testcontainers).
- Bỏ Caffeine khỏi báo cáo công nghệ.
- Mức C: không còn cần `LISTEN/NOTIFY` cho SSE.

## Xem lại khi

- Redis thường xuyên chạm `maxmemory`.
- Cần dùng Redis cho dữ liệu bền: khi đó phải bật lưu xuống đĩa và có ADR mới.

## Lịch sử

- 2026-11-26: tạo theo yêu cầu của chủ dự án (Redis là công nghệ cache chính), trạng thái Đã chốt (Đ-22).
- 2026-11-28: chủ dự án chọn ảnh `redis:8` (không dùng `valkey`); compose cục bộ và Testcontainers ghim `redis:8.12.0` (Đ-30).
