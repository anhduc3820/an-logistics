# 03. Chiến lược kiểm thử

| Lớp | Cách làm | Nơi lưu bằng chứng |
|---|---|---|
| API chức năng và BR | Bộ script Python (chỉ thư viện chuẩn) gọi REST thật; mỗi ca có mã `TC-…`, gắn mã tính năng; kiểm trạng thái HTTP, nội dung và đọc lại | `evidence/api/*.json`, script ở `evidence/api/scripts/` |
| Ma trận phân quyền | Mọi thao tác trong `openapi.yaml` × 5 vai trò + khách vãng lai | `evidence/api/permission-matrix.json` |
| Database | `psql` chỉ đọc trên `tms_qa` sau các thao tác ghi | trong từng ca, `evidence/logs/` |
| Giao diện Admin, Driver | Playwright (Chromium), mỗi vai một browser context riêng để cookie không đè nhau; thu console error, request lỗi, ảnh chụp | `evidence/screenshots/`, `evidence/traces/` |
| Offline | Bản build của Driver + `vite preview`, `context.setOffline(true)` | như trên |
| Bộ kiểm thử có sẵn | `./mvnw verify`, `pnpm verify`, Playwright `frontend/e2e` trên database vừa seed riêng (`tms_e2e`) | `evidence/logs/` |

## Quy ước

- Dữ liệu tạo mới có tiền tố `QA-TEST-` (tên, mã, biển số `QA…`).
- PASS chỉ khi kết quả nghiệp vụ đúng (đọc lại bằng API/DB), không chỉ vì HTTP 2xx. Không thực hiện được thì BLOCKED kèm lý do.
- Một nguyên nhân gốc = một bug. Ca hỏng do script sai được sửa script và chạy lại, không tính là bug.
- Không sửa mã nguồn, schema, hợp đồng API, test có sẵn.
- Mức độ: theo mục 9.2 của yêu cầu.
