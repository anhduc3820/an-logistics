# 4. API & sự kiện

Web điều phối và ứng dụng tài xế dùng chung một API REST tại `/api/v1`, mô tả bằng OpenAPI 3.1. Bên trong, các phân hệ báo cho nhau bằng sự kiện nghiệp vụ đi qua outbox; màn hình điều phối nhận cập nhật trực tiếp qua Server-Sent Events.

## Quy ước API

| Hạng mục | Quy ước |
| --- | --- |
| Đường dẫn | `/api/v1/{tài nguyên số nhiều}`, kebab-case: `/api/v1/orders/{id}/split`. Hành động nghiệp vụ là `POST` tới đường dẫn con mang tên động từ (`/cancel`, `/dispatch`, `/close`), không dùng `PATCH` để đổi trạng thái. API cho tài xế nằm dưới `/api/v1/driver/` |
| Dữ liệu | JSON, tên trường camelCase; ID là chuỗi UUID; thời điểm ISO 8601 có múi giờ (`2026-12-01T08:30:00Z`); ngày `YYYY-MM-DD`; liệt kê UPPER_SNAKE; số đo là số thập phân dạng chuỗi khi cần chính xác (`"1250.50"`) |
| Phân trang | Danh sách trên web: `?page=0&size=50&sort=createdAt,desc`, trả `{items, page, size, total}`, `size` tối đa 200. Luồng đồng bộ và dữ liệu lớn: `?cursor=&limit=`, trả `{items, nextCursor}` |
| Sửa đồng thời | Mọi yêu cầu sửa gửi kèm `version` đã đọc; lệch thì trả `409 VERSION_CONFLICT`, giao diện tải lại và báo người dùng |
| Chống gửi trùng | `POST` tạo mới nhận header `Idempotency-Key` (UUID); cùng người, cùng khoá trong 24 giờ trả lại kết quả cũ; cùng khoá mà khác thân yêu cầu thì `409 DUPLICATE` (Đ-05). Header không bắt buộc: thiếu thì xử lý như bình thường; khoá không phải UUID thì `400 MALFORMED_REQUEST` (Đ-31). Yêu cầu trước chưa có phản hồi sau 5 phút (máy chủ dừng giữa chừng) thì gửi lại được (Đ-72). Giao diện luôn gửi khoá qua `packages/api-client`. Sự kiện tài xế dùng `eventId` (BR-15) |
| Lỗi | Problem Details theo RFC 9457: `{type, title, status, detail, code, errors[], requestId}`. `code` là mã ổn định cho giao diện hiển thị tiếng Việt; `errors[]` là lỗi theo trường `{field, code, message}` |
| Xác thực | Cookie phiên `HttpOnly; Secure; SameSite=Lax` sau khi đăng nhập; yêu cầu ghi cần header `X-XSRF-TOKEN` (tab 7). Chưa đăng nhập: 401; không đủ quyền: 403; tài xế truy cập chuyến không phải của mình: 404. Quyền do jCasbin quyết định ở tầng use case (Đ-20); mỗi API công bố quyền cần có qua trường `x-permission` trong `openapi.yaml`: `public`, `authenticated`, hoặc `{allOf: […], anyOf: […]}` (bỏ khoá rỗng), lấy từ đánh dấu của use case khai ở controller bằng `@UseCaseEndpoint` (Đ-32). Quyền được hỏi trước khi đọc tham số và thân yêu cầu, nên thiếu quyền luôn là 403, không phải 400 hay 422 (Đ-76) |
| Đường dẫn ngoài `/api` | `/p/{code}`: ảnh công khai trong bảng kê (Đ-25); `/t/{code}`: trang theo dõi đơn (Đ-47). Cả hai có giới hạn số lần gọi |
| Phiên bản | Thay đổi trong `v1` chỉ được thêm (trường mới, endpoint mới). Thay đổi phá vỡ thì mở `v2` chạy song song ít nhất một đợt |
| Tài liệu | springdoc sinh OpenAPI từ mã; kiểm thử `OpenApiExportIT` trong `./mvnw verify` xuất ra `api/openapi.yaml`, CI so sánh với bản trong repo, khác mà không commit thì build lỗi (Đ-21). Giao diện sinh kiểu TypeScript từ file này bằng `openapi-typescript` và gọi qua `openapi-fetch` |
| Truy vết | Mỗi phản hồi có header `X-Request-Id`; cùng mã này xuất hiện trong log và nhật ký thao tác |

## Mã lỗi

| HTTP | `code` | Khi nào |
| --- | --- | --- |
| 400 | `MALFORMED_REQUEST` | JSON sai cú pháp, sai kiểu dữ liệu, thiếu trường kiểu số hoặc đúng/sai bắt buộc; biết trường nào thì `errors[].field` nêu tên trường (Đ-76). Thiếu tham số bắt buộc trên URL cũng vậy (Đ-77). Riêng `events:batch`: sự kiện sai chỉ bị từ chối riêng nó; cả yêu cầu bị từ chối khi có sự kiện không đọc được `eventId` (Đ-61) |
| 401 | `UNAUTHENTICATED`, `SESSION_REVOKED` | Chưa đăng nhập; phiên bị thu hồi (đăng xuất từ xa) |
| 403 | `FORBIDDEN` | Thiếu quyền; tự duyệt đề nghị của mình (BR-25) hoặc lần sửa của mình (BR-22, Đ-15) |
| 403 | `PASSWORD_CHANGE_REQUIRED` | Tài khoản còn mật khẩu do quản trị đặt gọi đường ngoài danh sách cho phép ở tab 7 (Đ-67) |
| 404 | `NOT_FOUND` | Không tồn tại hoặc không được xem |
| 409 | `VERSION_CONFLICT`, `INVALID_STATE_TRANSITION`, `DUPLICATE`, `WARNINGS_NOT_ACKNOWLEDGED` | Sửa đồng thời; chuyển trạng thái sai; trùng mã; gán, sửa hoặc gửi chuyến có cảnh báo BR-09 chưa xác nhận, hoặc chốt kỳ còn việc dở chưa xác nhận (Đ-71), kèm `warnings[]` (Đ-27, Đ-64) |
| 422 | `VALIDATION_FAILED`, `VEHICLE_NOT_ELIGIBLE`, `DRIVER_NOT_ELIGIBLE`, `PROOF_REQUIRED`, `PERIOD_CLOSED`, `PERIOD_NOT_READY`, `SPLIT_EXCEEDS_PARENT`, `REASON_REQUIRED`, `LAST_USER_MANAGER` | Vi phạm quy tắc nghiệp vụ (tab 2); lý do cụ thể nằm trong `errors[]`. Khi đổi quyền hoặc gán vai trò: `UNKNOWN_PERMISSION`, `UNKNOWN_ROLE` trong `errors[]`; chặn gỡ quyền `user.manage` hoặc khoá quản trị viên cuối cùng: `LAST_USER_MANAGER` (Đ-34); tra cứu nhật ký: `INVALID_RANGE`, `OUT_OF_RANGE` (Đ-32) |
| 426 | `APP_VERSION_UNSUPPORTED` | Ứng dụng tài xế thấp hơn `driver.min_app_version` (header `X-App-Version`). Riêng `events:batch` vẫn xử lý cả lô và trả kèm `results[]`, `serverTime` (Đ-03); `/driver/events/undeliverable` không bao giờ trả `426` (Đ-62) |
| 429 | `RATE_LIMITED` | Đăng nhập sai quá nhiều, gọi quá nhanh |
| 500 | `INTERNAL_ERROR` | Lỗi không lường trước; chỉ trả `requestId`, không lộ chi tiết |
| 503 | `SERVICE_UNAVAILABLE` | Cơ sở dữ liệu hoặc kho tệp tạm thời không dùng được, hoặc người khác đang giữ cùng chuyến, đơn, xe hay tài xế quá 5 giây; kèm header `Retry-After` (giây), gửi lại nguyên yêu cầu sau đó (Đ-61) |

Ví dụ phản hồi khi gán xe không đủ điều kiện:

```json
{
  "type": "https://tms.anlogistics.vn/errors/vehicle-not-eligible",
  "title": "Xe không đủ điều kiện",
  "status": 422,
  "code": "VEHICLE_NOT_ELIGIBLE",
  "errors": [
    {"field": "vehicleId", "code": "OVER_CAPACITY", "message": "Tải lớn nhất 8.450 kg > tải trọng 8.000 kg"},
    {"field": "vehicleId", "code": "DOCUMENT_EXPIRED", "message": "Đăng kiểm hết hạn 28/11/2026"}
  ],
  "requestId": "01JD8Z7Q3K9V2C"
}
```

Mã lý do khi gán (Đ-27):

| `code` chính | Mã trong `errors[]` hoặc `warnings[]` |
| --- | --- |
| 422 `VEHICLE_NOT_ELIGIBLE` (BR-07) | `OVER_CAPACITY`, `OVER_VOLUME`, `BODY_TYPE_MISMATCH`, `DOCUMENT_EXPIRED`, `VEHICLE_UNAVAILABLE` |
| 422 `DRIVER_NOT_ELIGIBLE` (BR-08) | `LICENSE_EXPIRED`, `LICENSE_CLASS_MISMATCH`, `MISSING_VEHICLE_WEIGHT`, `DRIVER_SUSPENDED` |
| 409 `WARNINGS_NOT_ACKNOWLEDGED` (BR-09) | `SCHEDULE_OVERLAP`, `NO_SHARE_CUSTOMER`, `MAX_CUSTOMERS_PER_TRIP` (Đ-48), `OVER_PALLET_CAPACITY`, `DRIVER_ON_LEAVE`. Không ghi gì; điều phối xác nhận rồi gửi lại kèm `acknowledgedWarnings` |
| 422 `VALIDATION_FAILED` (Đ-77) | `CUSTOMER_ARCHIVED`, `NOT_A_DRIVER_ACCOUNT`, `TOO_LARGE`, `INVALID_JSON`, `COORDINATE_PAIR_REQUIRED`. Giá trị mà CSDL không lưu được (quá lớn, có U+0000) thì chỉ có `detail`, không có `errors[]` |
| 422 `VALIDATION_FAILED` (Đ-38) | `TRIP_TIME_REQUIRED` (gán, xem `eligible-*`, sửa hoặc gửi chuyến đã gán mà chưa có giờ dự kiến), `STOP_SEQUENCE_INVALID` (thứ tự điểm khi sửa chuyến) |

## Danh mục endpoint

Danh mục này là khung; chi tiết trường dữ liệu nằm trong `api/openapi.yaml`. Cột "Quyền" dùng mã quyền ở tab 7: "công khai" là use case `@PublicEndpoint`, "đã đăng nhập" là `@AuthenticatedOnly`, còn lại là `@RequiresPermission` (ADR-23, Đ-25). Mọi danh sách đều có `GET` theo ID tương ứng, không liệt kê lại.

### Nền tảng

| Phương thức | Đường dẫn | Mục đích | Quyền | Mã |
| --- | --- | --- | --- | --- |
| POST | `/auth/login` · `/auth/logout` | Đăng nhập bằng số điện thoại + mật khẩu; đăng xuất | công khai / đã đăng nhập | PLT-01 |
| GET | `/me` | Người dùng hiện tại, vai trò, quyền (Casbin tính), cài đặt hiển thị | đã đăng nhập | PLT-02 |
| POST | `/me/password` | Đổi mật khẩu; thu hồi mọi phiên khác, giữ phiên đang dùng. Mã trong `errors[]`: `INVALID_CURRENT_PASSWORD`, `PASSWORD_UNCHANGED`, `PASSWORD_TOO_SHORT`, `COMMON_PASSWORD` (Đ-67) | đã đăng nhập | PLT-01 |
| GET, POST, PUT | `/users` | Quản lý tài khoản, gán vai trò, khoá/mở | `user.manage` | PLT-01 |
| POST | `/users/{id}/reset-password` · `/users/{id}/revoke-sessions` · `GET /users/{id}/sessions` · `POST /users/{id}/sessions/{sessionId}/revoke` | Đặt lại mật khẩu; xem và thu hồi từng phiên hoặc mọi thiết bị; `sessionId` là SHA-256 của mã phiên (Đ-72) | `user.manage` | PLT-01 |
| GET, PUT, POST | `/roles`, `/roles/{id}/permissions`, `/roles/{id}/archive` | Vai trò, tập quyền (ghi vào `identity.casbin_rule`, Đ-23) và lưu trữ vai trò tuỳ chỉnh | `user.manage` | PLT-02 |
| GET, PUT | `/settings` | Tham số vận hành; `affectsBilling` đánh dấu khoá làm đổi số liệu của mọi kỳ đang mở (Đ-70) | đọc: đã đăng nhập; ghi: `settings.manage` | PLT-05 |
| GET | `/integrations` | Trạng thái tích hợp ngoài: `PUSH`, `EMAIL`, `GEOCODING`, `VEHICLE_TRACKING`, `FILE_STORAGE`, mỗi cái `ON` hoặc `OFF` (bản giả lập tính là `OFF`); lần gửi được và lần lỗi gần nhất chỉ có cho `EMAIL`. Không trả khoá, địa chỉ hay nội dung lỗi | `settings.manage` | PLT-05 |
| GET, POST | `/system/failed-events`, `/system/failed-events/{id}/replay` | Sự kiện đã hết lượt phát lại: danh sách không kèm nội dung; phát lại một sự kiện, mỗi lần gọi một lượt, trả 202 và ghi `EVENT_REPLAYED`. 409 `INVALID_STATE_TRANSITION` với `EVENT_NOT_EXHAUSTED` hoặc `EVENT_HANDLER_MISSING` trong `errors[]` | `settings.manage` | PLT-05 |
| GET, POST, PUT | `/reason-codes` | Danh mục lý do theo nhóm | đọc: đã đăng nhập; ghi: `settings.manage` | PLT-05 |
| GET, POST | `/notifications`, `/notifications/{id}/read` | Thông báo trong ứng dụng của chính mình (`unreadOnly`, phân trang); của người khác trả 404 | đã đăng nhập | PLT-03 |
| GET | `/audit-log` | Tra cứu nhật ký (lọc theo đối tượng, người, thời gian). Chỉ có `audit.read.settlement` thì chỉ thấy dòng thuộc phần đối soát (lọc bằng `AccessScope`, tab 7). Tham số: `entityType`, `entityId`, `actorUserId`, `action` (khớp đúng mã, Đ-59), `from` (gồm), `to` (không gồm), `page`, `size`, `sort=occurredAt,asc\|desc`. Trả `id, occurredAt, actorUserId, actorRoles, action, entityType, entityId, before, after, reasonCode, reasonText, requestId`; `id` của dòng nhật ký là số nguyên theo DDL tab 3, ngoại lệ của quy ước ID; không trả `ip`, `userAgent` (Đ-32) | `audit.read` hoặc `audit.read.settlement` (`anyOf`, Đ-29) | PLT-04 |

### Danh mục và đội xe

| Phương thức | Đường dẫn | Mục đích | Quyền | Mã |
| --- | --- | --- | --- | --- |
| GET, POST, PUT | `/vehicle-types` | Loại xe | đọc: `masterdata.read`; ghi: `fleet.write` | MDM-01 |
| GET, POST, PUT | `/vehicles`, `/vehicles/{id}/documents` | Hồ sơ xe, giấy tờ kèm ảnh | đọc: `fleet.read`; ghi: `fleet.write` | MDM-02 |
| POST | `/vehicles/{id}/availability` | Đổi trạng thái sẵn sàng, bảo dưỡng, tạm ngưng | `fleet.status` | DSP-03 |
| GET, POST, PUT | `/drivers`, `/drivers/{id}/documents` | Hồ sơ tài xế, GPLX. Chỉ lập hồ sơ cho tài khoản đang hoạt động có `driver.self` (Đ-77) | đọc: `fleet.read`; ghi: `fleet.write` | MDM-03 |
| GET, POST, PUT | `/drivers/{id}/leaves` | Ngày nghỉ của tài xế (Đ-16) | đọc: `fleet.read`; ghi: `fleet.status` | MDM-03 |
| GET, POST, PUT | `/compliance-document-types` | Loại giấy tờ (Đ-14) | đọc: `fleet.read`; ghi: `fleet.write` | MDM-02 |
| GET | `/fleet/expiring-documents` | Giấy tờ đã hết hạn và hết hạn trong mốc nhắc xa nhất (Đ-38) | `fleet.read` | FLM-01 |
| GET, POST, PUT | `/customers`, `/customers/{id}/parties` | Khách hàng, bên gửi/nhận, yêu cầu bằng chứng | đọc: `masterdata.read`; ghi: `masterdata.write` | MDM-04 |
| GET, POST, PUT | `/contracts` | Hợp đồng, kỳ bảng kê, quy tắc xếp kỳ | đọc: `masterdata.read`; ghi: `contract.write` | MDM-05 |
| GET, POST, PUT | `/locations` | Địa điểm thường dùng | đọc: `masterdata.read`; ghi: `masterdata.write` | MDM-06 |
| GET | `/geocode?q=` | Tìm địa chỉ qua dịch vụ bản đồ (máy chủ gọi hộ, giữ khoá API) | `order.write` | ORD-01 |
| GET, POST, PUT | `/carriers` | Nhà xe thuê ngoài, xe và tài xế thường dùng | đọc: `masterdata.read`; ghi: `carrier.write` | MDM-07 |

### Đơn hàng và điều phối

| Phương thức | Đường dẫn | Mục đích | Quyền | Mã |
| --- | --- | --- | --- | --- |
| GET, POST, PUT | `/orders` | Tạo, sửa, tìm kiếm, lọc | đọc: `order.read`; ghi: `order.write` | ORD-01, ORD-05 |
| GET | `/orders/export` | Xuất Excel theo bộ lọc | `order.read` | ORD-05 |
| POST | `/orders/{id}/split` | Tách đơn | `order.write` | ORD-02 |
| POST | `/orders/{id}/cancel` · `/orders/{id}/reschedule` | Huỷ; hẹn lại (tạo lượt lấy hoặc giao mới; điểm đang trong chuyến, hoặc điểm lấy của đơn đã kết thúc mọi việc giao, trả `409 INVALID_STATE_TRANSITION`, Đ-37, Đ-63) | `order.write` | ORD-03 |
| POST | `/orders/{id}/uploads` | Xin URL ký sẵn để văn phòng tải ảnh (JPEG, PNG, tối đa 10 MB, hết hạn 15 phút) cho đơn trả hàng (Đ-36) | `order.write` | ORD-04 |
| POST | `/orders/{id}/return` | Tạo đơn trả hàng sau giao thất bại hoặc huỷ muộn. Tổng khối lượng, thể tích, số kiện, số pallet chép từ đơn gốc chỉ khi biết chắc; trả một phần, đã giao một phần (kể cả ở lượt giao trước), đơn gốc đã có đơn trả khác, hàng ở nhiều xe hoặc còn điểm chưa lấy được hàng thì để trống cho điều phối nhập (Đ-63) | `order.write` | ORD-04 |
| GET, POST | `/recurring-orders` | Danh sách (kèm lỗi sinh đơn chưa xử lý, `includeArchived`) và tạo mẫu đơn định kỳ (Đ-49, Đ-53) | đọc: `order.read`; ghi: `order.write` | ORD-06 |
| GET, PUT | `/recurring-orders/{id}` | Chi tiết (kèm 10 lần chạy gần nhất) và sửa mẫu; sửa không đổi đơn đã sinh | đọc: `order.read`; ghi: `order.write` | ORD-06 |
| POST | `/recurring-orders/{id}/pause` · `/resume` · `/archive` | Tạm dừng, chạy lại, lưu trữ mẫu; thân `{version}` | `order.write` | ORD-06 |
| GET | `/recurring-orders/{id}/preview?days=` | Các ngày sẽ sinh đơn và lỗi của lần chạy gần đây | `order.read` | ORD-06 |
| GET, POST | `/tracking-links?orderId=` | Lấy hoặc tạo đường dẫn theo dõi của đơn (Đ-47; POST idempotent tự nhiên nên không cần `Idempotency-Key`) | đọc: `order.read`; ghi: `order.write` | TRK-04 |
| POST | `/tracking-links/{id}/revoke` | Thu hồi đường dẫn | `order.write` | TRK-04 |
| GET | `/outbound-messages?orderId=` | Lịch sử thông báo đã gửi cho khách | `order.read` | PLT-07 |
| GET, PUT | `/customers/{id}/notification-settings` | Bật email, danh sách nhận, sự việc gửi | đọc: `masterdata.read`; ghi: `masterdata.write` | PLT-07 |
| GET, POST, PUT | `/trips` | Lập chuyến, thêm/bớt đơn, sắp thứ tự điểm. Tạo từ `orderIds`: gộp và sắp điểm theo Đ-37; đơn không gán được trả `ORDER_NOT_ASSIGNABLE`. Lọc `?date=&status=&code=`: ngày xét theo giờ dự kiến, thiếu thì theo giờ chạy, thiếu nữa thì theo giờ lập (`referenceAt` trong danh sách); `code` là một phần mã chuyến (Đ-69); `PUT` kiểm lại BR-07/08/09 với chuyến đã gán; thân `{version, orderIds, stopSequence?, plannedStartAt, plannedEndAt, acknowledgedWarnings?, outsource?}` (Đ-38). Chuyến thuê ngoài: `POST` thêm `kind: OUTSOURCED` và `outsource {carrierId, carrierPlate, driverName, driverPhone?}`, sửa được khi còn `DRAFT`; `/dispatch` đưa thẳng sang `IN_PROGRESS`, không gán và không nhận chuyến (Đ-42) | đọc: `trip.read`; ghi: `trip.dispatch` | DSP-01 |
| GET | `/trips/{id}/eligible-vehicles` · `/trips/{id}/eligible-drivers` | Danh sách kèm `reasons[]` (lý do loại) và `warnings[]` (cảnh báo BR-09) cho từng xe, tài xế (Đ-27). Tham số `?trailerId=`; `eligible-drivers` thêm `?vehicleId=` (Đ-38). `eligible-drivers` trả `defaultForVehicle`, tài xế mặc định của xe đứng đầu; web chỉ chọn sẵn khi họ không bị loại và không nghỉ | `trip.dispatch` | DSP-02 |
| POST | `/trips/{id}/assign` | Gán xe, rơ-moóc, tài xế (xác nhận cảnh báo bằng `acknowledgedWarnings`) | `trip.dispatch` | DSP-02 |
| POST | `/trips/{id}/dispatch` · `/trips/{id}/recall` · `/trips/{id}/cancel` | Gửi tài xế (`TRIP_NOT_ASSIGNED`, `TRIP_HAS_NO_TASK`; còn việc của đơn đã huỷ thì `409 INVALID_STATE_TRANSITION`, mỗi đơn một dòng `ORDER_CANCELLED` trong `errors[]`); thu hồi về Nháp; huỷ (bắt buộc lý do nhóm `CANCEL`, Đ-38; còn hàng trên xe thì `WARNINGS_NOT_ACKNOWLEDGED` với mã `CARGO_ON_BOARD`, gửi lại kèm `acknowledgedWarnings` để vẫn huỷ, Đ-60). `dispatch` kiểm lại BR-07, BR-08 và hỏi cảnh báo BR-09 chưa ai xác nhận: `409 WARNINGS_NOT_ACKNOWLEDGED`, gửi lại kèm `acknowledgedWarnings` (Đ-64) | `trip.dispatch` | DSP-01 |
| POST | `/trips/{id}/transfer` | Chuyển các điểm chưa làm sang chuyến mới; thân `{version, reasonCode (nhóm INCIDENT), reasonNote?}`, trả `{oldTrip, newTrip}` (Đ-40); việc được chuyển có đơn vừa huỷ thì `409 INVALID_STATE_TRANSITION`, mỗi đơn một dòng `ORDER_CANCELLED` như `/dispatch` (Đ-65) | `trip.dispatch` | DSP-04 |
| GET | `/trips/{id}/waybill.pdf` | Giấy vận tải PDF (Đ-18) | `trip.read` | DSP-01 |
| POST | `/trips/{id}/backfill-events` | Nhập bù (cùng định dạng sự kiện tài xế, bắt buộc lý do + ảnh). Thân `{reasonCode, note?, documentPhotoKeys, events}` (tối đa 10 ảnh, 50 sự kiện), trả `results` như `/driver/events:batch`. Endpoint thuộc phân hệ `execution` (Đ-24, Đ-42) | `trip.backfill` | DSP-05, DSP-06 |
| POST | `/trips/{id}/backfill-uploads` | URL ký sẵn để điều phối tải ảnh chứng từ nhập bù; thân và quy tắc khoá như `/driver/uploads` (Đ-42) | `trip.backfill` | DSP-06 |
| POST | `/trips/{id}/corrections` | Sửa số liệu sau hoàn thành; trả `baseValue` (km hoặc phút chờ gốc) và `totalDeviationPct` (chênh cộng dồn) (Đ-69) | `trip.edit_completed` | BR-22 |
| GET | `/corrections?status=` | Danh sách lần sửa, lọc theo trạng thái (Đ-43); lần còn chờ duyệt kèm `baseValue` và `totalDeviationPct` (Đ-69) | `edit.approve` | BR-22 |
| POST | `/corrections/{id}/approve` · `/reject` | Kế toán xác nhận lần sửa vượt ngưỡng; kỳ đã chốt thì không duyệt được nhưng vẫn từ chối được (Đ-71) | `edit.approve` | BR-22 |
| GET | `/dispatch-board?date=` | Dữ liệu màn hình điều phối trong ngày: đơn chờ (gồm cả đơn đã chạy dở mà còn điểm chưa thuộc chuyến, Đ-60), chuyến, lịch xe. Hôm nay thì `trips` gồm mọi chuyến đang chạy, kể cả quá giờ dự kiến (Đ-77). `waitingOrders` tối đa 200 đơn, `waitingTotal` là tổng số | `trip.read` | DSP-03 |
| GET, POST | `/work-items`, `/work-items/{id}/assign` · `/close` | Việc cần xử lý. `assign {version}` (chỉ tự nhận việc), `close {version, resolutionNote}` (Đ-38). `sourceRefType`, `sourceRefId` cho biết việc sinh từ đâu; việc có `sourceRefType = UndeliveredEvent` không đóng ở đây mà qua `/undelivered-events` (Đ-62). Danh sách có `driverName`, `driverPhone` của tài xế gây ra việc (SOS, sự cố, thao tác chưa gửi được); trống ở việc cũ, khi không rõ ai bấm và trong kết quả của `assign`, `close` (Đ-66) | đọc: `trip.read`; xử lý: `workitem.handle` | DSP-03 |
| POST | `/work-items/{id}/resolve-return` | Xử lý hàng còn trên xe: `{mode, version, deliveryLocationId?}`, `mode = ATTACH_TO_TRIP \| REDELIVER \| MANUAL` (Đ-17, Đ-41); đóng việc cần xử lý. `INVALID_STATE_TRANSITION` khi không còn hàng trên xe hoặc chuyến không còn chạy. Hàng lên xe ở chuyến khác thì việc lấy của đơn trả ghi ở chuyến đó, việc giao trả vào chuyến đang chạy; đơn đã giao hoặc đã trả một phần, đã có đơn trả tạo bằng tay còn hiệu lực, có hàng ở nhiều xe, hoặc có nhiều điểm lấy mà còn điểm chưa lấy được hàng, thì không gắn được vào chuyến, chỉ tạo đơn trả thủ công bằng `MANUAL` (Đ-63) | `workitem.handle` | ORD-04 |
| GET | `/undelivered-events/{id}` | Nội dung một thao tác điện thoại không gửi được: loại, giờ bấm, chuyến, điểm, lý do, `payload`, ảnh (`photos[{key, kind, checked, uploaded, usableAsDocument}]`; `checked = false` khi kho ảnh đang lỗi), `canEnter`. Không có toạ độ. Của công ty khác: `404` (Đ-62) | `trip.backfill` | DRV-09 |
| POST | `/undelivered-events/{id}/resolve` | `{resolution, note?, version}`, trả `204`. `DISMISSED` bắt buộc ghi chú; `ENTERED` chỉ nhận khi `driver_events` đã có đúng mã này. Đã xử lý rồi: `INVALID_STATE_TRANSITION`. Nhập bù bằng mã gốc qua `backfill-events` thì tự thành `ENTERED` (Đ-62) | `trip.backfill` | DRV-09 |
| GET | `/exports/{id}` | Trạng thái việc xuất file; khi xong trả URL ký sẵn (Đ-26) | `@AuthenticatedOnly`; use case kiểm người gọi là người tạo việc hoặc có quyền xuất tương ứng, sai thì 404 (Đ-29) | ORD-05, RPT-01, RPT-03 |

### Theo dõi, chứng từ, đối soát, báo cáo

| Phương thức | Đường dẫn | Mục đích | Quyền | Mã |
| --- | --- | --- | --- | --- |
| GET | `/fleet-map` | Vị trí mới nhất của mọi xe. Trạng thái chuyến và điểm kế tiếp lấy từ `/dispatch-board`, giao diện ghép theo `vehicleId` (Đ-24) | `map.view` | TRK-01 |
| GET | `/stream` | Server-Sent Events: vị trí, trạng thái chuyến, việc cần xử lý | `map.view` hoặc `trip.read` (`@RequiresPermission(anyOf = …)`, Đ-25) | TRK-01, DSP-03 |
| GET, PUT | `/tracking/device-mappings` | Gắn mã thiết bị GSHT với xe; `PUT {mappings: [{deviceId, vehicleId}]}` thay toàn bộ, ghép bị bỏ thì đóng `active_to` (Đ-42) | `fleet.write` | TRK-02 |
| GET | `/paperwork?status=&driverId=&customerId=&orderCode=&from=&to=` | Đơn còn nợ chứng từ gốc. `orderCode` khớp một phần mã đơn, không phân biệt hoa thường; `from` (gồm), `to` (không gồm) theo lúc tạo bản ghi, tức lúc tạo đơn (Đ-59) | `paperwork.read` | DOC-01 |
| POST | `/paperwork/{orderId}/receive` · `/return-to-customer` | Văn phòng đã nhận; đã trả khách. Thân `{version, note?}` (Đ-42) | `paperwork.office` | DOC-01 |
| GET | `/settlement/periods`, `/settlement/periods/{id}/lines` | Kỳ và dòng bảng kê | `statement.read` | RPT-01 |
| GET | `/settlement/periods/{id}/export?template=&format=xlsx\|pdf` | Xuất bảng kê theo mẫu | `statement.export` | RPT-01 |
| GET | `/settlement/awaiting-paperwork` | Dòng chờ chứng từ gốc, chưa vào kỳ (Đ-43) | `statement.read` | RPT-01, BR-23 |
| POST | `/settlement/periods/{id}/customer-confirmation` | Ghi ngày khách xác nhận | `statement.manage` | RPT-01 |
| GET | `/settlement/periods/{id}/readiness` | Việc còn dở của kỳ: `findings[]` gồm `code`, `severity` (`BLOCKER`, `WARNING`), `count`, `periodEnd`, tối đa 20 `orders[]` (Đ-71) | `statement.read` | RPT-02 |
| POST | `/settlement/periods/{id}/close` | Chốt kỳ, tạo phiên bản. Thân `{version, acknowledgedWarnings?}`; còn sự kiện chưa xử lý thì `422 PERIOD_NOT_READY`, còn cảnh báo chưa xác nhận thì `409 WARNINGS_NOT_ACKNOWLEDGED` (Đ-71) | `period.close` | RPT-02 |
| POST | `/settlement/periods/{id}/reopen-requests` · `/reopen-requests/{id}/approve` · `/reject` | Đề nghị mở lại; duyệt hoặc từ chối (Đ-43) | `period.reopen.request` / `period.reopen.approve` | RPT-02 |
| GET | `/settlement/reopen-requests` | Danh sách đề nghị mở lại (Đ-43) | `statement.read` | RPT-02 |
| GET | `/settlement/discrepancies?status=&periodId=` | Sai lệch của kỳ đã chốt, mới nhất trước, có phân trang (Đ-68) | `statement.read` | RPT-02, BR-24 |
| POST | `/settlement/discrepancies/{id}/ignore` | Bỏ qua sai lệch `{version, note}`; ghi nhật ký. `409 VERSION_CONFLICT` khi sai lệch đã đổi, `409 INVALID_STATE_TRANSITION` khi không còn mở, `422 REASON_REQUIRED` khi thiếu ghi chú (Đ-68) | `statement.manage` | RPT-02, BR-24 |
| GET | `/settlement/periods/{id}/versions`, `/versions/{a}/diff/{b}` | Xem và so sánh phiên bản | `statement.read` | RPT-02 |
| GET | `/reports/operations?from=&to=&groupBy=` · `/reports/kpis?from=&to=` · `/reports/shift-hours?from=&to=` (giờ ca theo tài xế, Đ-48 điểm 6) | Báo cáo vận hành theo `groupBy` = `DAY` \| `VEHICLE` \| `DRIVER` \| `CUSTOMER`, bảng chỉ số cả kỳ. Thiếu ngày thì lấy từ đầu tháng tới hôm nay; kỳ tối đa 366 ngày (Đ-44) | `report.read` | RPT-03 |
| POST | `/drivers/{id}/data-export` | Xuất ZIP dữ liệu một tài xế (hồ sơ, giấy tờ, chuyến, vị trí, đồng ý), tạo ngay trong yêu cầu, tải qua `GET /exports/{id}`; ghi `PERSONAL_DATA_EXPORTED` (Đ-45) | `user.manage` | tab 7 |
| GET | `/reports/operations/export?from=&to=&groupBy=` | Xuất Excel hai sheet (theo nhóm và chỉ số), tạo ngay trong yêu cầu, tải qua `GET /exports/{id}` (Đ-44) | `report.export` | RPT-03 |
| GET | `/t/{code}` (ngoài `/api`) | Trang theo dõi một đơn; ảnh qua `/t/{code}/photos/{n}` (302 tới URL S3 ký sẵn); hết hạn, thu hồi, không tồn tại đều 404 (Đ-47) | công khai, giới hạn 30 lần/phút/IP | TRK-04 |
| GET | `/p/{code}` (ngoài `/api`) | Ảnh trong bảng kê: trả 302 tới URL S3 ký sẵn 5 phút; mã hết hạn hoặc không tồn tại đều trả 404 (Đ-25) | công khai, giới hạn 30 lần/phút/IP | RPT-01 |

### Dành cho tài xế (`/api/v1/driver`)

| Phương thức | Đường dẫn | Mục đích | Mã |
| --- | --- | --- | --- |
| GET | `/driver/bootstrap` | Một lần gọi khi mở ứng dụng: ca đang mở, tham số, danh mục lý do, trạng thái đồng ý, khoá công khai VAPID (`vapidPublicKey`, không có khi chưa cấu hình; Đ-52). Không có hồ sơ: ứng dụng lấy họ tên qua `/me` (Đ-27) | DRV-01, PLT-06 |
| GET | `/driver/trips?since={cursor}` | Chuyến được giao và thay đổi kể từ lần đồng bộ trước (kèm điểm dừng, việc, hàng, yêu cầu bằng chứng, người liên hệ, trường giấy vận tải), `visibleTripIds` và `nextCursor` (Đ-37) | DRV-02 |
| GET | `/driver/trips/{id}` | Một chuyến; không được xem thì 404 (BR-19, Đ-37) | DRV-02 |
| POST | `/driver/events:batch` | Gửi tối đa 50 sự kiện; trả kết quả từng sự kiện (tab 5, kèm `reasonCode` khi `REJECTED`, Đ-39). Kiểu kết quả trong OpenAPI là `DriverEventBatchResult` (5 giá trị), khác `DriverEventStoredResult` (3 giá trị lưu trong DB) (Đ-02) | DRV-01–DRV-09 |
| POST | `/driver/events/undeliverable` | Bàn giao cho văn phòng tối đa 50 sự kiện mà `events:batch` không xử lý được. Thân `{deviceId, events}`; mỗi sự kiện chỉ bắt buộc `eventId`, thêm `reasonCode`, giá trị sai thì để trống, trường lạ và toạ độ bị bỏ. Trả `200 {accepted}`: những mã đã nhận, đúng như đã gửi; gửi lại không sinh thêm gì, nội dung khác thì thay nội dung của dòng còn mở. ≤ 10 lần/phút/thiết bị (Đ-62) | DRV-09 |
| POST | `/driver/client-logs` | Nhận log từ ứng dụng (≤ 50 dòng/lần, ≤ 10 lần/phút/thiết bị); chỉ ghi ra log, không lưu DB (Đ-10) | DRV-09 |
| POST | `/driver/uploads` | Xin URL ký sẵn để tải ảnh/chữ ký lên S3 (`{key, contentType, contentLength, sha256}`, ≤ 2 MB, hết hạn 15 phút, Đ-39) | DRV-05, DRV-07 |
| GET, POST | `/driver/consents` | Đọc trạng thái và đồng ý hoặc rút đồng ý xử lý vị trí | PLT-06 |
| POST, DELETE | `/driver/push-subscriptions` | Đăng ký (mỗi thiết bị một đăng ký; `channel` bỏ trống là `WEB_PUSH`: `endpoint` phải là HTTPS tới tên miền công khai, sai trả `ENDPOINT_INVALID`, thiếu khoá trả `KEYS_REQUIRED`; `channel: APNS` cho vỏ iOS cần `apnsToken`, sai trả `APNS_TOKEN_INVALID`, Đ-55), huỷ đăng ký (`?deviceId=`, bỏ trống thì huỷ mọi thiết bị của mình) | PLT-03 |

Tất cả endpoint tài xế yêu cầu quyền `driver.self` và chỉ trả dữ liệu theo BR-19 (lọc theo `trips.driver_user_id`, Đ-27). `/driver/consents` và `/driver/push-subscriptions` thuộc `identity`; các endpoint còn lại thuộc `execution`. Nhận chuyến, từ chối, bắt đầu, mốc giờ, bằng chứng, ngoại lệ, km, sự cố đều là sự kiện trong `events:batch`, không có endpoint riêng, để mọi thao tác của tài xế đi qua một đường duy nhất và hoạt động được khi mất sóng.

## Sự kiện nghiệp vụ

Sự kiện là `record` bất biến trong package `shared.events.<phân hệ phát>` (ADR-24), tên ở thì quá khứ. Chỉ phân hệ ghi ở cột "Phát bởi" được tạo và phát sự kiện đó. Mọi sự kiện có `eventId`, `occurredAt`, `companyId`, ID các đối tượng liên quan và ít dữ liệu nhất có thể; nơi nhận cần thêm thì gọi API của phân hệ phát, **nếu bảng phụ thuộc ở tab 1 cho phép**.

Ngoại lệ có chủ đích (ADR-22, Đ-07, Đ-24): khi nơi nhận không được gọi phân hệ phát, sự kiện mang đủ dữ liệu nơi nhận cần. Cụ thể là các sự kiện cho `settlement` (dựng dòng bảng kê) và các sự kiện giữa `execution`, `tracking`, `identity`. Những sự kiện này có thêm trường `schemaVersion`.

Cách phát và nhận:

1. Use case gọi `ApplicationEventPublisher.publishEvent(...)` bên trong giao dịch.
2. Spring Modulith ghi một dòng vào `event_publication` cho từng nơi nhận, cùng giao dịch với dữ liệu.
3. Sau khi giao dịch thành công, nơi nhận (`@ApplicationModuleListener`, chạy bất đồng bộ trong giao dịch riêng) xử lý và đánh dấu hoàn tất.
4. Nơi nhận lỗi thì bản ghi ở trạng thái `FAILED`; việc nền phát lại mỗi phút, tối đa 10 lần, sau đó cảnh báo qua CloudWatch. Hết lượt thì người có `settings.manage` phát lại qua `/system/failed-events` sau khi đã sửa nguyên nhân (`docs/runbooks/deploy.md`).

Vì có thể phát lại, **mọi nơi nhận phải idempotent**: xử lý cùng một `eventId` hai lần cho kết quả như một lần. Cách làm chung: ghi dấu vào `shared.processed_events` trong giao dịch của nơi nhận (Đ-31).

| Sự kiện | Phát bởi | Khi | Nơi nhận ở giai đoạn 1 |
| --- | --- | --- | --- |
| `OrderCreated`, `OrderUpdated`, `OrderSplit` | order | Tạo, sửa, tách đơn | documents (tạo bản ghi chứng từ gốc nếu cần); notification (bản chiếu theo dõi đơn; mang mã đơn và các điểm, Đ-47); dispatch nhận `OrderSplit` (huỷ việc còn trỏ tới đơn cha, BR-03); dispatch nhận `OrderUpdated` (đơn đã vào chuyến: sang phiên bản giấy vận tải mới, báo tài xế, huỷ việc trỏ tới điểm đã hẹn lại, Đ-37) |
| `OrderCancelled` | order | Huỷ đơn | dispatch (huỷ việc tại điểm, báo tài xế; huỷ muộn còn hàng thì mở một việc cần xử lý cho mỗi xe còn hàng, Đ-63), settlement |
| `RearrangedPickupStranded` | order | Việc giao cuối của đơn kết thúc mà điểm lấy hẹn lại chưa xong, hoặc đã lấy ở chuyến khác; mang `orderId`, `orderPointId`, `tripId` (chuyến của việc giao cuối), `pointCancelled`, `deliveryFailed` (có việc giao thất bại) (Đ-63) | dispatch (huỷ việc còn chờ của điểm, mở một việc cần xử lý) |
| `OrderStatusChanged` | order | Trạng thái tính lại thay đổi (mọi lần đổi, kể cả huỷ và kết thúc) | notification (trạng thái và lúc đơn kết thúc trên trang theo dõi, Đ-47, Đ-54), settlement (đơn đang giao lại, Đ-71) |
| `OrderCompleted` | order | Đơn kết thúc (mọi trạng thái cuối); mang mã đơn, khách hàng, hợp đồng, mã tham chiếu, loại đơn, các điểm (địa điểm, khung giờ, kết quả, `attempt_no`, bên gây ra), khối lượng thực giao, cờ huỷ muộn, đơn trả hàng liên kết (Đ-07), đơn cha và đơn gốc nếu có, địa chỉ nhập tay của điểm; `paperworkRequired` (Đ-43); đơn cha đã tách không phát (Đ-35) | settlement (tạo, cập nhật dòng bảng kê, xếp kỳ) |
| `TripDispatched`, `TripChanged`, `TripRecalled` | dispatch | Gửi, đổi, thu hồi chuyến; mang `tripId`, `tripCode`, `driverUserId` (Đ-27, Đ-37) | notification (đẩy tới tài xế) |
| `TripAccepted`, `TripRejected` | dispatch | Tài xế nhận hoặc từ chối; mang `tripId`, `tripCode`, `driverUserId`, `TripRejected` thêm `reasonCode` | notification (báo điều phối khi từ chối) |
| `TripStarted`, `TripCompleted`, `TripTransferred`, `TripCancelled` | dispatch | Thay đổi vòng đời chuyến. `TripCompleted` mang xe (hoặc nhà xe, biển số thuê ngoài), tài xế, loại xe thực dùng, biển số xe công ty (`vehiclePlate`, Đ-43), km đầu và cuối, mốc đến và rời của từng điểm (Đ-07, Đ-24) | execution (tính dữ kiện phát sinh), tracking (gắn vị trí vào chuyến, đo quãng đường), settlement; notification nhận `TripCancelled` để đẩy tới tài xế (mang `driverUserId`, `Urgency: high`, Đ-27) |
| `StopTaskChanged` | dispatch | Việc tại điểm được tạo, bỏ khỏi chuyến, chuyển chuyến, huỷ, kết thúc, hoặc chuyến của nó bắt đầu, bị huỷ, kết thúc khi việc chưa làm (`CANCELLED`, Đ-60); mang `orderId`, `orderPointId`, `stopTaskId`, `tripId`, `taskStatus`, `tripStatus` (Đ-29) | order (cập nhật `order_points.status`, tính lại trạng thái đơn) |
| `TripStopPlanChanged` | dispatch | Chuyến đổi trạng thái, đổi điểm hoặc thứ tự, điểm kết thúc hoặc bị bỏ qua; mang `tripId`, `tripStatus`, `vehicleId`, `stops[]` (Đ-47) | notification (vị trí xe trên trang theo dõi) |
| `StopTaskCompleted` | dispatch | Một việc tại điểm kết thúc; mang kết quả (`status`), mốc giờ, người nhận thực tế, bằng chứng `[{proofId, kind, s3Key}]`, `paperworkCollected`, cờ `backfilled` (Đ-07, Đ-24) | documents (tài xế đã thu chứng từ), settlement, notification (báo khách, Đ-47); mang thêm `palletsDelivered`, `palletsReturned` (Đ-50). `order` dùng `StopTaskChanged` (Đ-29) |
| `StopIssueReported` | execution | Tài xế ghi ngoại lệ hoặc việc thất bại (`issueType` trống); mang số lượng theo dòng hàng (Đ-17) | dispatch (tạo việc cần xử lý; xử lý hàng còn trên xe theo Đ-17), notification |
| `IncidentReported`, `SosRaised` | execution | Sự cố, SOS. `SosRaised` mang thêm `outsideShift` (máy chủ không có ca đang mở) và `pressedAt` (giờ bấm); hai trường trống ở sự kiện của phiên bản trước (Đ-66) | dispatch (tạo việc cần xử lý; SOS mức `CRITICAL`), notification (đẩy tới người có `workitem.handle` và danh sách trực, Đ-19) |
| `SosEscalated` | dispatch | SOS chưa có người nhận sau `sos.escalate_after_min` phút (Đ-19, Đ-24) | notification (đẩy thêm cho người có `sos.escalation`) |
| `SyncConflictDetected`, `DataAnomalyDetected` | execution | BR-16, BR-17, BR-14 | dispatch (tạo việc cần xử lý); settlement nghe `DataAnomalyDetected` (Đ-71) |
| `UndeliveredEventReceived` | execution | Điện thoại bàn giao một sự kiện không gửi được; mang loại, giờ bấm, chuyến (chỉ khi thuộc công ty), không mang nội dung (Đ-62) | dispatch (tạo việc `DATA_ANOMALY`; `SOS_RAISED` thì `SOS` mức `CRITICAL`), notification (chỉ `SOS_RAISED`: báo như `SosRaised`) |
| `UndeliveredEventResolved` | execution | Sự kiện đã bàn giao được xử lý xong: đã vào `driver_events` hoặc bị bỏ qua; có thể tới trước `UndeliveredEventReceived` (Đ-62) | dispatch (đóng việc cần xử lý) |
| `CorrectionRequested` | dispatch | Sửa số liệu vượt ngưỡng | notification (báo Kế toán), settlement (việc còn dở của kỳ, Đ-71) |
| `CorrectionRejected` | dispatch | Kế toán từ chối lần sửa (Đ-71) | settlement |
| `CorrectionApplied` | dispatch | Lần sửa có hiệu lực (ngay, hoặc sau khi Kế toán duyệt) (Đ-08) | execution (tính lại dữ kiện), settlement (gắn cờ `edited`), reporting |
| `BillableFactsRecorded` | execution | Tính xong hoặc tính lại dữ kiện của một chuyến; mang toàn bộ dữ kiện và `revision` (Đ-08) | settlement (cập nhật dòng bảng kê; bỏ qua bản có `revision` cũ hơn) |
| `TripDistanceMeasured` | tracking | Đo xong quãng đường cả chuyến và từng chặng (hoặc cờ `distance_unavailable`) (Đ-24) | execution (BR-14, km có hàng / rỗng) |
| `VehiclePositionStale` | tracking | Xe đang có chuyến mà không có vị trí mới quá `tracking.stale_alert_min` phút (Đ-24) | dispatch (tạo việc cần xử lý `DATA_ANOMALY`) |
| `PhoneLocationsRecorded` | execution | Tài xế gửi `LOCATION_SAMPLES` khi đang trong ca (Đ-24), mang thêm `vehicleId`, `tripId` của chuyến đang chạy (Đ-40) | tracking (ghi `location_points` nguồn `PHONE` nếu còn đồng ý) |
| `DocumentExpiring`, `DocumentExpired` | fleet | Việc nhắc hạn hằng ngày; mang `documentId, ownerType, ownerId, ownerLabel` (biển số), `docTypeName, expiresOn, daysLeft, driverUserId` (chỉ với GPLX) (Đ-38) | notification |
| `PaperworkStatusChanged` | documents | Chuyển trạng thái chứng từ gốc | settlement (cập nhật cột trạng thái chứng từ) |
| `PeriodClosed`, `PeriodReopenRequested`, `PeriodReopened` | settlement | Chốt, đề nghị mở, mở lại kỳ. `PeriodClosed` và `PeriodReopened` mang `periodId`, `orderIds`, `tripIds` (Đ-43); `PeriodClosed` thêm `customerId` (Đ-47) | order, dispatch (khoá/mở sửa dữ liệu thuộc kỳ), notification (báo Ban giám đốc; báo khách bảng kê sẵn sàng) |
| `PeriodDiscrepancyDetected` | settlement | Có sai lệch mới, hoặc sai lệch đang mở đổi nội dung; mang kỳ và đơn, không mang giá trị (Đ-68) | notification (báo người có `period.close`, một lần cho mỗi kỳ trong một ngày nghiệp vụ) |
| `CustomerNotificationSettingsChanged` | masterdata | Đổi cấu hình thông báo của khách (Đ-47) | notification (giữ bản sao) |
| `AccountLocked` | identity | Tài khoản bị khoá vì sai mật khẩu quá nhiều (Đ-72) | notification (báo người có quyền `user.manage`) |
| `UserDisabled` | identity | Quản trị khoá một tài khoản đang mở (Đ-74) | dispatch (mỗi chuyến còn mở của tài xế một việc `DRIVER_UNAVAILABLE`) |
| `DriverAvailabilityChanged` | fleet | Tài xế bị tạm ngưng, lưu trữ hoặc làm việc trở lại; chỉ khi thật sự đổi (Đ-74) | dispatch (như trên, khi không còn làm việc được) |
| `ConsistencyIssueFound` | reporting | Kiểm tra ban đêm thấy một bản ghi lệch; mang tên kiểm tra, mã bản ghi, chuyến và đơn nếu có (Đ-74) | dispatch (tạo việc `DATA_ANOMALY`, một việc đang mở cho mỗi bản ghi) |
| `ConsentGranted`, `ConsentWithdrawn` | identity | Tài xế đồng ý hoặc rút đồng ý (Đ-24) | execution và tracking (mỗi bên giữ bảng tra cứu đồng ý; bỏ toạ độ, ngừng nhận vị trí điện thoại khi không còn đồng ý) |

Vị trí từ thiết bị giám sát hành trình (khoảng 2 dòng mỗi giây) **không** đi qua outbox: ghi thẳng vào `location_points` và đẩy ra luồng cập nhật trực tiếp bên dưới.

## Cập nhật trực tiếp cho màn hình điều phối

Web điều phối mở một kết nối `GET /api/v1/stream` (Server-Sent Events) khi vào màn hình bản đồ hoặc màn hình điều phối. Chọn SSE thay vì WebSocket vì luồng chỉ một chiều, chạy qua HTTP thường, trình duyệt tự kết nối lại.

| Loại tin | Nội dung | Tần suất |
| --- | --- | --- |
| `position` | `vehicleId`, nguồn, thời điểm; toạ độ và tốc độ lấy qua `/fleet-map` (Đ-40) | Gộp theo lần hỏi API thiết bị (mỗi 30 giây) |
| `trip` | `tripId`, `status` (trạng thái chuyến; điểm hiện tại lấy qua `/dispatch-board`, Đ-40) | Khi có thay đổi |
| `work-item` | `workItemId` (nội dung lấy qua `/work-items`, Đ-40) | Khi có thay đổi |
| `heartbeat` | Rỗng | 25 giây, giữ kết nối qua proxy |

Tin trên luồng chỉ là gợi ý làm mới: giao diện nhận tin rồi tải lại dữ liệu qua API thường (TanStack Query `invalidateQueries`), nên mất tin không làm sai dữ liệu. Tin được phát qua Redis pub/sub kênh `tms:{env}:sse`, để máy chủ nào đang giữ kết nối của người dùng cũng gửi được. Cách này dùng ngay từ mức A (một máy, cùng đường mã), nên lên mức C có nhiều máy chủ không phải sửa mã (Đ-22, ADR-20).
