# P06 · Nền giao diện, web quản trị đợt 1

> Đợt 1 · Chức năng: giao diện của PLT-01, PLT-02, PLT-05, MDM-01…MDM-07 · Cần xong trước: P04 (API), P05 (API danh mục cho T05) · Nhánh gợi ý: `feat/PLT-01-admin-login`, `feat/MDM-04-admin-customers`…

## Mục tiêu

Dựng ba package dùng chung (`api-client`, `domain`, `ui`) và vỏ web điều phối, rồi làm các màn hình quản trị đợt 1. Mọi màn hình sau (đơn, điều phối, đối soát) dùng lại đúng nền này.

## Đọc trước (bắt buộc)

- `docs/09-quy-chuan-phat-trien.md` § Quy ước giao diện
- `docs/bao-cao-cong-nghe.md` § 2.3 (thư viện web điều phối), đoạn mở đầu § 4 (TanStack Router cho bộ lọc trên URL, RHF + Zod, TanStack Query), § 4.1–4.2 cột Giao diện
- `docs/04-api-su-kien.md` § Quy ước API (phân trang, `version`, Problem Details, `code`), § Mã lỗi
- `docs/07-bao-mat.md` § Đăng nhập và phiên (CSRF, không lưu thông tin đăng nhập ở localStorage)
- `docs/02-nghiep-vu.md` § Vòng đời trạng thái (mã trạng thái cho `packages/domain`)
- `docs/adr/ADR-19-maven-va-giao-dien-tinh.md`, `ADR-09-nen-ban-do-pmtiles-maplibre.md`; `docs/06-tich-hop-ben-ngoai.md` § Nền bản đồ

## Task

### P06-T01 · `packages/api-client`

- `openapi-typescript` sinh kiểu từ `api/openapi.yaml`; `openapi-fetch` làm client; middleware gắn `X-XSRF-TOKEN`, `X-Request-Id`; kiểu lỗi Problem Details có `code`, `errors[]`.
- `pnpm gen:api` chạy thật; CI kiểm mã sinh khớp `openapi.yaml`.
- Không tự viết kiểu trùng với API ở bất kỳ app nào (ESLint `no-restricted-imports` nếu cần).

### P06-T02 · `packages/domain` và `packages/ui`

- `domain`: mã trạng thái chuyến, điểm dừng, việc tại điểm, đơn, chứng từ gốc, việc cần xử lý kèm nhãn tiếng Việt; bảng ánh xạ `code` lỗi → câu tiếng Việt; định dạng ngày `dd/MM/yyyy HH:mm` giờ Việt Nam và số kiểu Việt Nam (`8.450,5 kg`). Kiểm thử Vitest cho định dạng.
- `ui`: theme antd, locale `vi_VN`, thành phần `<Can permission="…">` đọc quyền từ `/me`, hiển thị lỗi theo trường từ `errors[]`, hộp thoại xung đột phiên bản (409 `VERSION_CONFLICT` → tải lại và báo).

### P06-T03 · Vỏ `apps/admin`

- TanStack Router (bộ lọc danh sách nằm trên URL), TanStack Query, trang đăng nhập, buộc đổi mật khẩu lần đầu, menu theo quyền, xử lý 401/`SESSION_REVOKED` → về trang đăng nhập.
- Chữ hiển thị trong `vi.ts` của từng tính năng; không viết cứng chuỗi trong JSX.

### P06-T04 · Màn hình nền tảng

- Tài khoản (danh sách, tạo, sửa, khoá/mở, đặt lại mật khẩu, xem và thu hồi phiên theo thiết bị); vai trò (bảng quyền dạng ô đánh dấu); cài đặt (biểu mẫu sinh từ thông tin khoá); danh mục lý do theo nhóm, sắp thứ tự; tra cứu nhật ký thao tác (lọc, xem trước/sau).

### P06-T05 · Màn hình danh mục và đội xe

- Loại xe; khách hàng + bên gửi/nhận + phần "Yêu cầu bằng chứng"; hợp đồng có xem trước 3 kỳ kế tiếp; địa điểm với MapLibre (kéo ghim cổng, vẽ vòng bán kính, ô tìm chờ 400 ms, tối thiểu 3 ký tự); nhà xe + xe, tài xế thường dùng; xe + giấy tờ (antd `Upload` PUT thẳng lên S3 bằng URL ký sẵn, nhãn hạn theo màu); tài xế + GPLX + ngày nghỉ + "hạng cần có".
- Bản đồ dùng PMTiles từ bucket tĩnh, không dùng `tile.openstreetmap.org`; ghi công "© OpenStreetMap contributors".

### P06-T06 · Kiểm thử giao diện

- Vitest + Testing Library cho biểu mẫu phức tạp (Zod khớp giới hạn máy chủ).
- Dựng khung Playwright (chạy trên Compose trong CI); chưa có luồng bắt buộc nào ở phase này, chỉ một luồng khói: đăng nhập → mở danh sách khách hàng.

## Tiêu chí ra phase

- [x] Không có `any`, `dangerouslySetInnerHTML`, chuỗi tiếng Việt viết cứng trong JSX (ESLint chặn; toàn bộ chữ nằm trong `vi.ts`).
- [x] Mọi lời gọi API qua `packages/api-client` (sinh từ `api/openapi.yaml` qua `pnpm gen:api`).
- [ ] Chủ dự án đã xem các màn hình trên `staging` (DoD: chữ hiển thị đọc lại, không thuật ngữ kỹ thuật).

## Điểm chặn / câu hỏi

- CSP của Caddy còn `style-src 'unsafe-inline'` vì antd chèn thẻ `<style>` (Đ-33): chuyển sang nonce hoặc CSS tách rồi bỏ (`infra/Caddyfile`, kiểm ở `infra/tests/caddy.test.sh`). CSP đó cũng chặn `fetch` tới `blob:`/`data:`, xem PDF trong iframe và script inline (kể cả do `vite-plugin-pwa` chèn): cần thì nới có chủ đích và thêm kiểm thử.
- File PMTiles Việt Nam và bucket `…-static` (cục bộ có thể đặt file nhỏ trong RustFS, bucket `tms-local-static`).
