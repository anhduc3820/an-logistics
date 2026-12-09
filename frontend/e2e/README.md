# Kiểm thử đầu cuối Playwright (`frontend/e2e`)

Khung kiểm thử đầu cuối cho `apps/admin` (dựng từ `P06-T06`, bổ sung đủ 10 luồng chính ở các phase P08–P17).

## Chạy cục bộ (khi đã khởi động stack Compose + `ops/seed`)

```bash
cd frontend
pnpm exec playwright install chromium
E2E_BASE_URL=http://localhost:5173 pnpm exec playwright test -c e2e/playwright.config.ts
```

## App tài xế, bắt đầu chuyến và làm hết các điểm (`driver-trip-execution.spec.ts`, luồng 3)

Cùng điều kiện với `driver-trips.spec.ts`, cộng thêm: Chromium chạy với camera giả (`--use-fake-device-for-media-stream`, đã đặt trong spec) và MinIO/RustFS của stack cục bộ để ảnh tải lên được. Chưa chạy được trên máy phát triển (chưa có Docker); cần chạy trên stack thật trước khi coi luồng 3 là xong (P11, tiêu chí ra phase). Kết thúc chuyến bật ở P13.

## App tài xế (`driver-trips.spec.ts`)

Cần `ops/seed` đã chạy (chuyến `CX-DEMO-0001`). Phục vụ app tài xế đã build ở cùng nguồn với API, rồi đặt `E2E_DRIVER_URL` (mặc định `http://localhost:5174/driver/`). Chuyến đã nhận rồi thì chạy lại vẫn được; muốn thử bước nhận chuyến lần nữa phải nạp dữ liệu mới.
