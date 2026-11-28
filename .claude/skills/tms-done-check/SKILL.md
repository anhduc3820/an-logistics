---
name: tms-done-check
description: Kiểm Definition of Done và độ khớp mã–tài liệu cho một task TMS trước khi commit hoặc mở PR. Dùng sau khi viết xong mã một task Pxx-Tyy, hoặc khi người dùng hỏi "xong chưa", "đã đủ chưa".
---

# Kiểm tra xong task

Chạy từng mục, ghi **bằng chứng** (lệnh + kết quả, hoặc `file:dòng`). Mục nào không đạt thì sửa rồi kiểm lại; không đánh dấu đạt khi chưa chạy.

## A. Lệnh phải xanh

- [ ] `cd backend && ./mvnw verify` (unit, IT với PostGIS + Redis thật, Modulith verify, ArchUnit, Spotless, JaCoCo `domain/` ≥ 90%, sinh `api/openapi.yaml`)
- [ ] Có đổi giao diện: `cd frontend && pnpm verify` (lint, typecheck, test, build; Đ-30)
- [ ] `git diff --exit-code api/openapi.yaml` sau khi build (file sinh ra đã được commit)

## B. Đặc tả (đối chiếu bằng Grep, ghi trích dẫn)

- [ ] Tên lớp, bảng, cột, trường API, giá trị liệt kê đúng bảng thuật ngữ `docs/02-nghiep-vu.md` và DDL (tab 3 hoặc Đ-xx).
- [ ] Mỗi BR mà task chạm tới có ít nhất một kiểm thử đúng và một kiểm thử vi phạm, tên chứa mã (`BR07_…`).
- [ ] Mỗi use case mới có đúng một đánh dấu quyền; mã quyền đúng cột "Quyền" ở `docs/04-api-su-kien.md` và ma trận ở `docs/07-bao-mat.md`.
- [ ] Endpoint mới có trong `EndpointPermissionIT` (5 vai trò: 2xx / 403 / 404) và có `x-permission`.
- [ ] Sự kiện mới: record trong `shared.events.<phân hệ phát>`, phát bởi đúng phân hệ ở cột "Phát bởi"; listener idempotent và có kiểm thử phát lại.
- [ ] Chỉ gọi phân hệ có trong bảng phụ thuộc `docs/01-kien-truc.md`; không JOIN/FK xuyên schema.
- [ ] Thay đổi dữ liệu nghiệp vụ có `AuditRecord` (BR-30).
- [ ] Tham số nghiệp vụ đọc qua `SettingsApi` với khoá có trong Đ-12; không viết cứng.
- [ ] Migration mới tên `V{yyyyMMddHHmm}__{schema}_{mô_tả}.sql`; không sửa migration cũ; bảng nghiệp vụ có cột chung và `version`; liệt kê là `text` + `CHECK`; số đo `numeric`; toạ độ `geography(Point,4326)`.
- [ ] Không `Instant.now()`; không log số điện thoại, toạ độ, mật khẩu, token, URL ký sẵn; không cache dữ liệu cá nhân trong Redis.
- [ ] Giao diện: chữ trong `vi.ts`, nhãn trạng thái từ `packages/domain`, gọi API qua `packages/api-client`, định dạng ngày/số kiểu Việt Nam.

## C. Tài liệu đi cùng mã

- [ ] Tab bị ảnh hưởng đã cập nhật trong cùng PR (tab 3 khi đổi bảng, tab 4 khi đổi API/sự kiện, tab 5 khi đổi giao thức tài xế, tab 7 khi đổi quyền).
- [ ] Có quyết định mới: đã thêm Đ-xx (và ADR nếu là kỹ thuật), đã được chủ dự án chốt.
- [ ] Thư viện mới: lý do ghi trong PR.
- [ ] Trạng thái task/phase trong `docs/plan/README.md` đã cập nhật.

## D. Kết quả

Trả về bảng ngắn: mục | đạt/không | bằng chứng. Nếu còn mục "không", nói rõ việc còn lại; không tuyên bố task xong.
