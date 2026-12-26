# Triển khai chính thức và quay lại bản cũ

Quy tắc ở `docs/08-ha-tang-van-hanh.md` § Quy trình CI/CD. `staging` tự triển khai khi merge vào `master` (`.github/workflows/main.yml`); `production` triển khai bằng tag phiên bản (`.github/workflows/deploy-prod.yml`).

## Chuẩn bị một lần (chủ dự án, trên GitHub)

1. **Settings → Environments → New environment** tên `production`:
   - **Required reviewers**: chọn người duyệt. Để **Prevent self-review** tắt nếu chỉ có một người. Không có người duyệt thì workflow tự dừng ở bước `verify`.
   - **Deployment branches and tags**: *Selected*, thêm tag `v*.*.*` và nhánh `master`, để một nhánh khác không chạy tay được workflow đã sửa.
   - Bỏ chọn **Allow administrators to bypass configured protection rules**.
2. **Settings → Rules → Rulesets**: chặn **tạo**, xoá và ghi đè tag `v*` (chỉ chủ dự án được bỏ qua). Tag nằm trên commit nào thì chạy workflow của commit đó, nên người gắn được tag và người duyệt là hai chốt còn lại.
3. **Settings → Secrets and variables → Actions → Secrets**: `AWS_PROD_DEPLOY_ROLE_ARN` = đầu ra `deploy_role_arn` của `infra/terraform/envs/prod` (mang mã tài khoản, đặt ở biến thì hiện trong log công khai).
4. Tab **Variables**:

| Biến | Lấy từ |
| --- | --- |
| `AWS_REGION` | vùng đã dựng |
| `AWS_PROD_STATIC_BUCKET` | đầu ra `buckets.static` của `prod` |
| `AWS_STAGING_STATIC_BUCKET` | đầu ra `buckets.static` của `staging` |
| `PROD_DOMAIN` | miền của `production` |
| `AWS_PROD_DEPLOY_ENABLED` | `true`, đặt sau cùng |

## Tài khoản kiểm tra nhanh (một lần mỗi môi trường)

Sau mỗi lần triển khai, `infra/bin/smoke.sh` đăng nhập, xuất một file rỗng và tải một ảnh thử lên S3. Các bước đó cần hai tài khoản riêng, khai báo ở **Secrets** (kho công khai, không đặt ở Variables):

| Secret (`STAGING_…` cho `main.yml`, `PROD_…` cho `deploy-prod.yml`) | Tài khoản |
| --- | --- |
| `…_SMOKE_PHONE`, `…_SMOKE_PASSWORD` | Văn phòng, xem được tham số hệ thống và đơn hàng |
| `…_SMOKE_DRIVER_PHONE`, `…_SMOKE_DRIVER_PASSWORD` | Tài xế, không gán chuyến |

- Chưa đặt thì lần triển khai vẫn xanh, nhưng nhật ký ghi `bỏ qua: …`: khi đó **không có gì chứng minh ảnh lưu được**.
- Đăng nhập một lần bằng tay để đổi mật khẩu ban đầu trước khi đặt secret.
- Ảnh thử luôn ghi đè lên một khoá cố định (`proofs/{companyId}/2020/01/…0001.jpg`); file xuất tự xoá sau 7 ngày.
- Báo `S3 từ chối ảnh thử: HTTP 403`: xem chính sách bucket `proofs` và quyền của vai trò máy.

## Trạng thái của tích hợp ngoài

Thông báo đẩy, email, nguồn vị trí và tìm địa chỉ luôn có trạng thái viết rõ trong `infra/terraform/envs/{env}/main.tf` (`push_sender`, `mail_sender`, `tracking_provider`, `geocoding_provider`); `none` là tắt. Terraform ghi chúng vào `/tms/{env}/config/…`, nên **không sửa bốn tham số này bằng tay**: lần `apply` sau sẽ ghi đè. Thiếu một tham số thì `render-env.sh` dừng trước khi thay bản đang chạy; `prod` có giá trị lạ hoặc bản giả lập thì ứng dụng không khởi động.

Bật một tích hợp: đặt khoá đi kèm trong SSM trước, rồi đổi giá trị trong `main.tf`, `apply`, triển khai lại.

## Khoá VAPID cho thông báo đẩy (một lần mỗi môi trường)

Chủ dự án chạy trên máy mình (Git Bash, cần `openssl`); không gửi khoá qua chat, không commit.

```bash
openssl ecparam -name prime256v1 -genkey -noout -out vapid.pem
# bí mật: PKCS#8, base64 một dòng
openssl pkcs8 -topk8 -nocrypt -in vapid.pem -outform DER | openssl base64 -A; echo
# công khai: điểm 65 byte, base64url
openssl ec -in vapid.pem -pubout -outform DER 2>/dev/null | tail -c 65 | openssl base64 -A | tr '+/' '-_' | tr -d '='; echo
```

Đặt trong SSM dưới `/tms/{env}/`: `push/vapid-private-key` (SecureString), `push/vapid-public-key`, `push/vapid-subject` (`mailto:…` hoặc `https://…`). Xoá `vapid.pem`. Đổi `push_sender` thành `"webpush"` trong `infra/terraform/envs/{env}/main.tf`, `apply`, rồi triển khai lại để sinh `.env`.

**Đổi khoá làm mất mọi đăng ký:** ứng dụng đăng ký lại khi tài xế mở màn hình chính lúc có mạng; trước đó tài xế không nhận được thông báo.

## Khoá tìm địa chỉ Vietmap

Đặt `/tms/{env}/geocoding/vietmap-api-key` (SecureString), đổi `geocoding_provider` thành `"vietmap"` trong `infra/terraform/envs/{env}/main.tf`, `apply`, rồi triển khai lại. Chưa bật thì ô tìm địa chỉ không gợi ý gì.

## Triển khai

1. Chọn commit trên `master` mà job `deploy-staging` đã xanh, và đã kiểm trên `staging`.
2. Gắn tag rồi đẩy lên (thay số phiên bản và mã commit):

```powershell
git tag v1.0.0 <mã commit>
```

```powershell
git push origin v1.0.0
```

3. Trong khung **03:00–06:00** giờ Việt Nam, mở lần chạy `deploy-prod` và bấm **Review deployments → Approve**.
4. Workflow chụp snapshot ổ đĩa (`Snapshot=pre-deploy`, giữ 14 bản), chép đúng gói đã chạy ở `staging` sang bucket `prod`, triển khai qua SSM rồi chạy kiểm tra nhanh (`/actuator/health`, và đăng nhập, tải ảnh, xuất file nếu đã có tài khoản kiểm tra). Gián đoạn khoảng 20–40 giây.
5. Sau đó mở trang quản trị và trang tài xế để kiểm bằng mắt.

Khung giờ tính lúc job chạy (sau khi duyệt) và kiểm lại ngay trước khi khởi động lại ứng dụng. Duyệt ngoài khung thì job đỏ; vào khung bấm **Re-run failed jobs** rồi duyệt lại. Lần chạy cũ còn chờ duyệt thì huỷ, vì mỗi lúc chỉ một lần triển khai `prod` được chạy. Không re-run hay duyệt lần chạy của một tag cũ hơn bản đang chạy: nó hạ phiên bản `prod`.

## Vá lỗi nghiêm trọng ngoài khung

**Actions → deploy-prod → Run workflow** trên nhánh `master`, điền `tag` và `out_of_window_reason`. Lý do chỉ có hiệu lực ở lần chạy đầu: re-run không vượt được khung, phải chạy tay lần mới. Lý do hiện trong log và phần tóm tắt của lần chạy. Kho công khai: không ghi tên khách, số điện thoại hay chi tiết lỗ hổng chưa vá.

## Quay lại bản cũ

1. Chạy tay `deploy-prod` trên `master` với **tag trước đó** (điền lý do nếu ngoài khung). Migration theo kiểu hai bước nên bản cũ chạy được trên cơ sở dữ liệu mới.
2. Nếu SSM báo lỗi, xem log group `/tms/prod/app`; trên máy (Session Manager) có `/opt/tms/last-failed-deploy.log`, `/opt/tms/.current_tag` và `/opt/tms/.previous_tag`.
3. Chỉ khôi phục snapshot hoặc pgBackRest khi migration **làm hỏng dữ liệu** (`docs/runbooks/restore.md`): khôi phục là mất các thao tác sau thời điểm chụp.

ECR giữ 20 ảnh `tms-app` mới nhất (tab 8). Tag cũ hơn 20 lần merge vào `master` không còn ảnh, và workflow dừng ở bước kiểm ảnh; khi đó phải revert trên `master`, chờ `staging` xanh rồi gắn tag mới.

## Sự kiện hết lượt phát lại

Khi nào: cảnh báo "có bản ghi FAILED" không tự hết. Nơi nhận của một sự kiện nghiệp vụ đã lỗi 11 lần (lần đầu và 10 lần phát lại, tab 4 § Sự kiện nghiệp vụ), nên việc nền không thử nữa. Không cần vào cơ sở dữ liệu; cần một tài khoản có `settings.manage`.

1. **Đăng nhập** từ máy của người trực. Mật khẩu gõ vào, không nằm trên dòng lệnh:

   ```bash
   URL=https://<miền>; JAR=$(mktemp); read -rp 'Số điện thoại (+84…): ' P; read -rsp 'Mật khẩu: ' W; echo
   printf '{"phone":"%s","password":"%s","client":"WEB"}' "$P" "$W" |
     curl -sS -o /dev/null -w '%{http_code}\n' -c "$JAR" -H 'Content-Type: application/json' -d @- "$URL/api/v1/auth/login"
   unset W
   ```

2. **Xem danh sách.** `total` là số bản ghi, `items` là tối đa 200 bản cũ nhất: nơi nhận, loại sự kiện, số lần đã chạy, lúc phát. Nội dung sự kiện không bao giờ hiện:

   ```bash
   curl -sS -b "$JAR" "$URL/api/v1/system/failed-events" | python3 -m json.tool
   ```

3. **Tìm và sửa nguyên nhân trước.** Tìm tên nơi nhận trong log CloudWatch; phần lớn trường hợp cần triển khai bản sửa. Phát lại khi nguyên nhân còn đó chỉ lỗi thêm một lần.
4. **Phát lại từng bản**, thay `<id>` bằng `id` ở bước 2:

   ```bash
   X=$(awk '$6 == "XSRF-TOKEN" {print $7}' "$JAR")
   curl -sS -w '%{http_code}\n' -b "$JAR" -H "X-XSRF-TOKEN: $X" -X POST "$URL/api/v1/system/failed-events/<id>/replay"
   ```

   - `202`: đã đưa vào chạy lại. Mỗi lần gọi là một lượt, có dòng `EVENT_REPLAYED` trong nhật ký.
   - `409` `EVENT_NOT_EXHAUSTED`: đã xử lý xong, đang chạy, hoặc còn lượt tự động. Không cần làm gì.
   - `409` `EVENT_HANDLER_MISSING` (`replayable` là `false`): bản đang chạy không còn loại sự kiện hoặc nơi nhận này. Cần bản sửa trong mã; các sự kiện khác vẫn chạy.
5. **Xem lại danh sách.** Bản ghi biến mất là xong. Còn đó, với số lần tăng thêm 1, là vẫn lỗi: quay lại bước 3. Bấm hai lần không gây trùng, vì nơi nhận bỏ qua sự kiện đã xử lý (Đ-31).
6. Xoá file cookie: `rm "$JAR"`.
