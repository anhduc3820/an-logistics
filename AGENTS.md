# AGENTS.md – Hệ thống Quản lý & Điều phối Vận tải

## Đọc trước khi làm
- docs/02-nghiep-vu.md: thuật ngữ, trạng thái, quy tắc BR-xx. Tên trong mã PHẢI theo bảng thuật ngữ.
- docs/01-kien-truc.md: danh sách phân hệ và phân hệ nào được gọi phân hệ nào.
- docs/03-co-so-du-lieu.md, docs/04-api-su-kien.md trước khi sửa bảng hoặc API.
- docs/bao-cao-cong-nghe.md: thư viện và kỹ thuật cho từng chức năng.
- docs/dinh-chinh-dac-ta.md: nhật ký các chỗ đã sửa so với bản gốc (Đ-01…Đ-68); DDL các bảng phụ và dữ liệu khởi tạo nằm ở đây. docs/adr/: mỗi ADR một file (ADR-01…ADR-28), quy trình và mẫu ở docs/adr/README.md; mục lục ở docs/11-adr.md. Đổi quyết định kỹ thuật thì viết ADR mới, không sửa ADR cũ.
- Task luôn ghi mã chức năng (vd. DSP-02) và BR liên quan. Không rõ thì hỏi, không tự đoán nghiệp vụ.

## Làm theo plan
- Danh sách việc: docs/improvement-plan/03-engineering-backlog.md (ENG-xxx), đã chuyển thành kế hoạch EP-001…EP-030; tra ở docs/engineering/migration/source-mapping.md, thứ tự ở migration-report.md. Việc ghi BLOCKED (DEC-xx) phải chờ quyết định.
- Quy trình: docs/engineering/README.md, quy tắc ở .claude/rules/engineering-workflow.md. Trong Claude Code, người dùng gõ /import-plan, /init-plan, /verify-plan, /impl-plan, /review-plan, /workflow-status; agent khác làm theo cùng quy tắc và cùng file kế hoạch docs/engineering/plans/EP-NNN-*.md.
- Không viết mã theo kế hoạch chưa được duyệt. Trước commit, đối chiếu diff với đặc tả và mục "Done means" trong CLAUDE.md.
- Mã Pxx trong tài liệu cũ thuộc kế hoạch phase đã gỡ ngày 2026-12-22 (còn trong lịch sử git).
- Plan chỉ sắp thứ tự việc. Plan vênh với docs/ thì docs/ đúng, sửa plan.

## Lệnh
- Backend: cd backend && ./mvnw verify        (kiểm thử tích hợp cần Docker; chưa có Docker: -DskipITs; KHÔNG dùng Gradle)
- Định dạng mã: ./mvnw spotless:apply
- Chạy cục bộ: chép infra/.env.example thành infra/.env, docker compose -f infra/compose.local.yaml --env-file infra/.env up -d, nạp biến infra/.env vào shell, rồi cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
- Frontend: cd frontend && pnpm i && pnpm dev:admin | pnpm dev:driver
- Kiểm và build giao diện (file tĩnh): cd frontend && pnpm verify   (lint, typecheck, test, build; Đ-30)
- Sinh client API: pnpm gen:api   (sau khi sửa controller)
- Kiểm tra trước khi xong: cd backend && ./mvnw verify && cd ../frontend && pnpm verify
- Hạ tầng: bash infra/tests/terraform-check.sh (không cần tài khoản AWS). Agent không terraform apply, không đặt bí mật; việc đó của chủ dự án (docs/runbooks/).

## Quy tắc bắt buộc
- Nghiệp vụ nằm trong domain/ của đúng phân hệ; không import nội bộ phân hệ khác (Modulith verify sẽ lỗi).
- Sự kiện giữa phân hệ là record thuần trong shared.events.<phân hệ phát>; chỉ phân hệ chủ được tạo và phát (ADR-24). Mỗi phân hệ chỉ công khai <Module>Api.
- Chỉ gọi phân hệ có trong bảng phụ thuộc (docs/01-kien-truc.md). Cần dữ liệu của phân hệ không được gọi thì chép dữ liệu vào lúc xảy ra hoặc mang theo sự kiện; không thêm lời gọi, không JOIN.
- Không JOIN sang bảng của phân hệ khác; không tạo khoá ngoại xuyên schema.
- Phân quyền bằng jCasbin, không dùng @PreAuthorize. Mỗi use case có đúng một đánh dấu: @RequiresPermission(Permission.X) theo mã quyền (docs/07-bao-mat.md, không theo tên vai trò), @AuthenticatedOnly, @PublicEndpoint hoặc @SystemOnly.
- Chính sách quyền chỉ ghi qua use case của identity, cùng giao dịch với nhật ký; không sửa enforcer trong bộ nhớ trước khi commit.
- Redis chỉ làm cache và kênh tin; không lưu dữ liệu cần bền, không cache dữ liệu cá nhân. Mất Redis thì ứng dụng vẫn phải chạy đúng.
- Không sửa migration đã commit; tạo file mới. Thay đổi phá vỡ làm hai bước.
- Không UPDATE/DELETE driver_events, audit_log, statement_versions.
- Thời gian lấy từ Clock; lưu UTC; ngày nghiệp vụ theo Asia/Ho_Chi_Minh.
- Mọi BR có kiểm thử mang mã BR trong tên. Endpoint mới có kiểm thử quyền.
- Không ghi số điện thoại, toạ độ, mật khẩu, token vào log.
- Không thêm thư viện mới khi chưa ghi lý do trong PR; không thêm dịch vụ hạ tầng mới khi chưa có ADR.
- Chữ hiển thị tiếng Việt đặt trong vi.ts, không viết cứng trong JSX.

## Khi xong một task
- Cập nhật openapi.yaml, docs/ liên quan, và ghi mã chức năng vào commit.
