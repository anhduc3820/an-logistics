# Kế hoạch chi tiết P06 · Nền giao diện và web quản trị đợt 1

> Nguồn chuẩn: `docs/plan/P06-frontend-nen-web-quan-tri.md`, `docs/09-quy-chuan-phat-trien.md`, `docs/bao-cao-cong-nghe.md` § 2.3 & § 4.1–4.2, `docs/04-api-su-kien.md`, `docs/07-bao-mat.md`.
> Nhánh thực hiện: `feat/P06-frontend-admin` (từ `master` `482d7cc`).

## Kiểm tra điều kiện tiên quyết

- `master` sạch tại `482d7cc` (đã merge PR #52 P04 và PR #53 P05).
- `api/openapi.yaml` đã cập nhật đủ 3.227 dòng cho toàn bộ endpoint P04 (`PLT-01`, `PLT-02`, `PLT-04`, `PLT-05`, `PLT-06`) và P05 (`MDM-01`…`MDM-07`).
- Môi trường cục bộ có Node/pnpm chạy `cd frontend && pnpm verify` (lint, typecheck, test, build) không cần Docker.

## Danh sách task

### P06-T01 · `packages/api-client`
- Cài `openapi-typescript` và `openapi-fetch`; bật script `pnpm gen:api` sinh `frontend/packages/api-client/src/generated/schema.d.ts` từ `../api/openapi.yaml`.
- Tạo `createApiClient` dùng `openapi-fetch` với `credentials: 'include'`, middleware gắn `X-XSRF-TOKEN` (đọc từ cookie `XSRF-TOKEN` cho mọi request ghi) và `X-Request-Id` (`crypto.randomUUID()`), parse chuẩn `ProblemDetails` (`code`, `title`, `status`, `errors[]`, `requestId`).
- Bổ sung kiểm thử Vitest cho middleware CSRF + `X-Request-Id` + parse `ProblemDetails`.
- Cập nhật `.github/workflows/pr.yml` (hoặc kiểm trong `frontend` job) đảm bảo mã sinh khớp `api/openapi.yaml`.

### P06-T02 · `packages/domain` và `packages/ui`
- `packages/domain`:
  - Bản đồ trạng thái (chuyến, điểm dừng, việc tại điểm, đơn hàng, chứng từ gốc, việc cần xử lý, trạng thái xe/tài xế) kèm nhãn tiếng Việt và màu hiển thị.
  - Bảng ánh xạ 20 `ErrorCode` (`api/openapi.yaml` / tab 4) → câu thông báo tiếng Việt thân thiện (không thuật ngữ kỹ thuật).
  - Định dạng ngày giờ (`dayjs` + `utc` + `timezone`, cố định `Asia/Ho_Chi_Minh`, `dd/MM/yyyy HH:mm` và `dd/MM/yyyy`) và định dạng số (`Intl.NumberFormat('vi-VN')`, ví dụ `8.450,5 kg`).
  - Kiểm thử Vitest cho định dạng ngày giờ, số, ánh xạ lỗi và trạng thái.
- `packages/ui`:
  - `TmsThemeProvider` bọc `antd` `ConfigProvider` locale `vi_VN` + `App`.
  - `AuthPermissionsContext` + `<Can permission="…" anyOf={…}>` đọc quyền từ `/me`.
  - `FieldErrorsAlert` / helper gắn `errors[]` vào React Hook Form, và `VersionConflictModal` xử lý 409 `VERSION_CONFLICT` (tải lại dữ liệu mới nhất).
  - Kiểm thử Vitest + Testing Library cho `<Can>` và `VersionConflictModal`.

### P06-T03 · Vỏ `apps/admin`
- Cài `@tanstack/react-router`, `@tanstack/react-query`, `react-hook-form`, `@hookform/resolvers`, `zod`, `@ant-design/icons`.
- Dựng `QueryClientProvider` + xử lý toàn cục `401` / `SESSION_REVOKED` → xoá cache `/me` và điều hướng về `/login`.
- Trang `/login` (đăng nhập bằng số điện thoại + mật khẩu, `client: 'WEB'`), trang `/change-password` bắt buộc khi `mustChangePassword === true`.
- Khung `AppLayout` với menu điều hướng ẩn/hiện theo quyền từ `/me`, nút đăng xuất, thông tin người dùng hiện tại.
- Toàn bộ chữ hiển thị tiếng Việt đặt trong `vi.ts` của từng tính năng, không viết cứng trong JSX.

### P06-T04 · Màn hình nền tảng (`PLT-01`, `PLT-02`, `PLT-04`, `PLT-05`)
- **Tài khoản (`/users`)**: danh sách phân trang + bộ lọc tìm kiếm/trạng thái trên URL, tạo/sửa/khoá/mở, đặt lại mật khẩu, xem và thu hồi phiên theo thiết bị hoặc thu hồi tất cả.
- **Vai trò (`/roles`)**: danh sách vai trò, ma trận quyền dạng ô đánh dấu theo phân hệ, lưu trữ vai trò tuỳ chỉnh.
- **Cài đặt (`/settings`)**: biểu mẫu sinh từ danh sách 22 khoá cài đặt và lưu hàng loạt.
- **Danh mục lý do (`/reason-codes`)**: lọc theo 11 nhóm lý do, tạo/sửa, sắp `sortOrder`, lưu trữ.
- **Nhật ký thao tác (`/audit-log`)**: lọc theo `entityType`, `entityId`, `actorUserId`, khoảng thời gian trên URL, drawer xem chi tiết `before` / `after`.

### P06-T05 · Màn hình danh mục và đội xe (`MDM-01`…`MDM-07`)
- **Loại xe (`/vehicle-types`)**: danh sách, tạo/sửa/lưu trữ, loại xe + kiểu thùng + tải trọng/khối lượng toàn bộ.
- **Khách hàng (`/customers`)**: danh sách tìm kiếm trên URL, tạo/sửa kèm mục "Yêu cầu bằng chứng" và chứng từ gốc, tab quản lý bên gửi/nhận (`/customers/{id}/parties`).
- **Hợp đồng (`/contracts`)**: danh sách lọc theo khách hàng, tạo/sửa, xem trước **3 kỳ bảng kê kế tiếp** tính ngay theo `periodType` + `periodAnchorDay`.
- **Địa điểm (`/locations`)**: cài `maplibre-gl` + `pmtiles`, hook `useMapLibre` riêng (dùng `pmtiles://` từ `VITE_PMTILES_URL` hoặc nền vector tối giản cục bộ, tuyệt đối không gọi `tile.openstreetmap.org`, luôn hiển thị `© OpenStreetMap contributors`), kéo ghim cổng, vẽ vòng bán kính geofence, ô tìm địa chỉ `/api/v1/geocode` debounce 400 ms tối thiểu 3 ký tự.
- **Nhà xe thuê ngoài (`/carriers`)**: danh sách, tạo/sửa, thêm xe và tài xế thường dùng.
- **Xe & giấy tờ (`/vehicles`)**: danh sách lọc theo chi nhánh/nhóm/trạng thái trên URL, tạo/sửa, đổi trạng thái sẵn sàng (`AVAILABLE`/`MAINTENANCE`/`SUSPENDED`), quản lý loại giấy tờ (`/compliance-document-types`) và giấy tờ xe kèm nhãn màu theo hạn.
- **Tài xế (`/drivers`)**: danh sách, tạo/sửa, xem hồ sơ chi tiết (gọi `GET /drivers/{id}`), quản lý GPLX (`LAW_2024`/`LEGACY_2017`), quản lý ngày nghỉ (`/drivers/{id}/leaves`).

### P06-T06 · Kiểm thử giao diện & khung Playwright
- Kiểm thử Vitest + Testing Library cho biểu mẫu phức tạp (schema Zod khớp giới hạn máy chủ: tạo khách hàng, hợp đồng xem trước 3 kỳ, tạo xe chuẩn hoá biển số, đăng nhập).
- Dựng khung Playwright (`frontend/e2e/playwright.config.ts` và `frontend/e2e/smoke.spec.ts`: đăng nhập → mở danh sách khách hàng).
- Chạy `cd frontend && pnpm verify` (lint, typecheck, test, build) và `cd backend && ./mvnw verify -DskipITs` xanh toàn bộ, cập nhật `docs/plan/README.md` và `docs/plan/P06-frontend-nen-web-quan-tri.md`.

## Lưu ý / Điểm chặn không chặn code P06
- CSP Caddy (`style-src 'unsafe-inline'` cho antd) và file PMTiles Việt Nam trên bucket `…-static` giữ ghi nhận để xử lý khi triển khai `staging`.
- Mọi lời gọi API đi qua `@tms/api-client`, không dùng `any`, không `dangerouslySetInnerHTML`, chữ tiếng Việt đặt trong `vi.ts`.
