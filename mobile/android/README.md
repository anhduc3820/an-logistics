# Vỏ Android (Trusted Web Activity) của ứng dụng tài xế

P23-T01, ADR-27. TWA chỉ mở `https://<tên miền>/driver/` toàn màn hình trong Chrome; mã nghiệp vụ vẫn là PWA
`frontend/apps/driver`, nên **cập nhật bản web không cần phát hành lại ứng dụng**. Thông báo dùng Web Push sẵn có
(Chrome trong TWA hỗ trợ), máy chủ không đổi.

## Thứ có trong thư mục này

- `twa-manifest.template.json`: cấu hình Bubblewrap; các `__…__` do CI điền (`.github/workflows/android-release.yml`).
  Muốn build trên máy: sao thành `twa-manifest.json` (đã bị `.gitignore`), điền giá trị, rồi `bubblewrap build`.
- Không có khoá ký, keystore hay mật khẩu trong kho. Chủ dự án giữ khoá, bản sao ở SSM hoặc secret của CI.

## Việc chủ dự án phải làm (agent không làm)

1. Tạo tài khoản Google Play Console (công ty đứng tên) và chốt `packageId` (đề xuất `vn.anlogistics.tms.driver`).
2. Tạo khoá ký, nạp vào GitHub: secret `ANDROID_KEYSTORE_B64` (keystore base64), `ANDROID_KEYSTORE_PASSWORD`,
   `ANDROID_KEY_PASSWORD`; biến kho `ANDROID_KEY_ALIAS`, `ANDROID_PACKAGE`, `ANDROID_RELEASE_DOMAIN` (tên miền `prod`).
3. Lấy dấu vân tay SHA-256 của chứng chỉ ký (Play Console → Tính toàn vẹn của ứng dụng, hoặc
   `keytool -list -v -keystore …`) và đặt SSM `/tms/prod/config/android-sha256` và `config/android-package`; Caddy sẽ
   phục vụ `/.well-known/assetlinks.json`. Thiếu bước này thì TWA hiện thanh địa chỉ.
4. Thêm biểu tượng PNG 512×512 tại `frontend/apps/driver/public/icons/icon-512.png` (hiện chỉ có `icon.svg`).
5. Tải `.aab` lên kênh thử nội bộ (xem `docs/runbooks/phat-hanh-app-tai-xe.md`).

## Phát hành

Gắn tag `driver-android-vX.Y.Z` lên commit trên `master`. Job `android-release` build `.aab` đã ký và đưa lên
artifact của lần chạy; chưa nạp secret thì job thoát với thông báo rõ, không đỏ. Số `appVersion` lấy từ số lần chạy
của workflow (tăng đơn điệu), `appVersionName` từ tag.
