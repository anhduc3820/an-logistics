# Khôi phục khi mất máy chủ hoặc dữ liệu

Quy định ở `docs/08-ha-tang-van-hanh.md` § Sao lưu và khôi phục: RPO 15 phút, RTO 4 giờ. Thời gian giữ bản sao lưu: ADR-26.

| Có gì | Ở đâu | Dùng khi |
| --- | --- | --- |
| WAL và bản full/differential | `s3://<bucket backups>/pgbackrest/` | mặc định: khôi phục tới thời điểm bất kỳ trong 7–14 ngày |
| Snapshot ổ đĩa | EC2 → Snapshots (`Snapshot=daily`, `Snapshot=pre-deploy`) | kho pgBackRest hỏng hoặc mất |
| Ảnh và file | versioning của bucket, phiên bản cũ giữ 30 ngày | xoá nhầm file |

Redis không cần khôi phục (chỉ là cache, ADR-20).

Mọi lệnh trên máy chạy bằng root qua **Session Manager** (EC2 → Connect → Session Manager). Session Manager vào bằng `ssm-user`, nên trước hết chuyển sang root rồi đặt hàm tắt:

```bash
sudo -i
```

```bash
cd /opt/tms
c() { docker compose --project-directory /opt/tms -f compose.yaml --env-file .env "$@"; }
```

## 1. Dựng lại máy (mất máy chủ)

Bỏ qua nếu máy còn chạy.

1. Trong `infra/terraform/envs/<env>`: `terraform apply` (cả cấu hình, không dùng `-target`). Được EC2 mới giữ Elastic IP cũ. Máy `prod` hỏng nhưng còn tồn tại: tắt bảo vệ chống xoá (EC2 → Actions → Instance settings → Change termination protection) rồi `terraform apply -replace=module.env.aws_instance.app`; ổ cũ được giữ lại (`delete_on_termination = false`).
2. Tải gói của bản đang chạy; gói có sẵn `bootstrap.sh` và mọi cấu hình:

```bash
export AWS_REGION=ap-southeast-1 sha=<mã commit đang chạy> env=<staging|prod>
bucket=$(aws ssm get-parameter --name /tms/$env/config/bucket-static --query Parameter.Value --output text)
mkdir -p /tmp/release && aws s3 cp s3://$bucket/releases/$sha/release.tgz /tmp/release.tgz
tar -C /tmp/release -xzf /tmp/release.tgz
TMS_ENV=$env bash /tmp/release/bootstrap.sh
```

3. Đặt `compose.yaml`, `.env` và script vào chỗ, nhưng **chưa khởi động ứng dụng** (chạy tiếp trong cùng phiên):

```bash
cd /opt/tms
install -m 0644 /tmp/release/compose.yaml /tmp/release/Caddyfile /opt/tms/
install -m 0755 /tmp/release/bin/*.sh /opt/tms/bin/
TMS_ENV=$env APP_TAG=$sha DB_IMAGE_TAG=$(sed -n 's/^DB_IMAGE_TAG=//p' /tmp/release/VERSION) \
  bash /tmp/release/bin/render-env.sh /opt/tms/.env
export DOCKER_CONFIG=/root/.docker
c() { docker compose --project-directory /opt/tms -f compose.yaml --env-file .env "$@"; }
```

Mã commit đang chạy: `/opt/tms/.current_tag` trên máy cũ, hoặc lần chạy xanh gần nhất của `deploy-prod` / `main`.

## 2. Khôi phục cơ sở dữ liệu bằng pgBackRest

1. Dừng hẹn giờ và ứng dụng, để không ai ghi thêm:

```bash
systemctl stop tms-backup-full.timer tms-backup-diff.timer tms-wal-age.timer 2>/dev/null || true
c stop app db
```

2. **Bắt buộc nếu máy còn dữ liệu:** EC2 → Volumes → ổ của máy → **Create snapshot**, chờ xong. `--delta restore` ghi đè và xoá thư mục dữ liệu đang có, kể cả WAL chưa kịp đẩy; chọn sai thời điểm hoặc khôi phục dở dang thì snapshot này là đường lui duy nhất.
3. Xem các bản đang có: `c run --rm --no-deps -u postgres --entrypoint pgbackrest db --stanza=tms info`.
4. Chuẩn bị thư mục dữ liệu (máy mới):

```bash
c run --rm --no-deps --entrypoint install db -d -o postgres -g postgres -m 0700 /var/lib/postgresql/18/docker
```

5. Khôi phục. Chọn **một** trong hai:
   - Tới thời điểm mới nhất (mất máy, hỏng ổ):

```bash
c run --rm --no-deps -u postgres --entrypoint pgbackrest db --stanza=tms --delta restore
```

   - Tới trước một sự cố dữ liệu (xoá nhầm, migration hỏng). Ghi giờ kèm múi giờ, ngay **trước** sự cố:

```bash
c run --rm --no-deps -u postgres --entrypoint pgbackrest db --stanza=tms --delta \
  --type=time --target="2026-12-31 14:25:00+07" --target-action=promote restore
```

Mọi thao tác sau thời điểm đó bị mất. Thao tác tài xế còn trong hàng chờ của điện thoại sẽ gửi lại; dữ liệu nhập ở văn phòng phải nhập lại.

6. Khởi động cơ sở dữ liệu và chờ hết khôi phục (`f` là xong):

```bash
c up -d --wait db
c exec -T -u postgres db psql -d tms -Atc 'select pg_is_in_recovery()'
```

## 3. Chạy lại và kiểm tra

1. **Kiểm dữ liệu trước khi cho người dùng vào**: số dòng và thời điểm mới nhất của dữ liệu quan trọng (`c exec -T -u postgres db psql -d tms`). Sai thời điểm thì làm lại mục 2 với `--target` khác.
2. Triển khai lại bản đang chạy: `bash /opt/tms/bin/deploy.sh <env> <mã commit>`. Bước này khởi động ứng dụng và Caddy, kiểm đường đẩy WAL và bật lại hẹn giờ.
3. Kiểm `https://<miền>/actuator/health`; đăng nhập và mở màn hình điều phối (từ P04).
4. Khi đã chấp nhận kết quả, chạy một bản đầy đủ: `bash /opt/tms/bin/backup.sh full`. **Không chạy sớm hơn:** mỗi bản full chạy tay đẩy bản cũ hết hạn sớm (ADR-26), có thể mất đúng bản cần để khôi phục lại.
5. Báo điều phối viên. Báo tài xế mở lại ứng dụng để gửi các thao tác còn trong hàng chờ.
6. Ghi sự cố vào sổ vận hành: thời điểm, thời gian gián đoạn, dữ liệu mất.

## Mất bucket backups hoặc kho pgBackRest hỏng

Dùng snapshot ổ đĩa (mất dữ liệu tới tối đa một ngày, hoặc từ lần triển khai gần nhất). EC2 → Snapshots: chọn bản `Snapshot=daily` hoặc `pre-deploy` mới nhất trước sự cố.

- **Máy cũ còn:** EC2 → máy → **Actions → Monitor and troubleshoot → Replace root volume**, chọn snapshot (chỉ nhận snapshot của chính ổ gốc máy đó).
- **Máy đã mất:** dựng máy mới (mục 1), tạo volume từ snapshot trong cùng Availability Zone, gắn vào máy mới làm ổ phụ, rồi chép dữ liệu cơ sở dữ liệu sang. `lsblk` cho tên thiết bị của ổ phụ:

```bash
mkdir -p /mnt/old && mount -o nouuid /dev/nvme1n1p1 /mnt/old
c up --no-start db
data=/var/lib/docker/volumes/tms_pgdata/_data
mv $data $data.bo && cp -a /mnt/old$data $data
umount /mnt/old
```

PostgreSQL tự phục hồi như sau mất điện. Khởi động `c up -d --wait db` và kiểm dữ liệu trước. Sau đó chuẩn bị kho sao lưu, vì `deploy.sh` ở mục 3 kiểm đúng kho này:

- **Mất bucket:** `terraform apply` để tạo lại bucket rỗng.
- **Kho còn nhưng hỏng** (`stanza-create` hoặc `check` báo lỗi): xoá kho cũ. **Lệnh này xoá mọi bản sao lưu còn lại**, chỉ làm sau khi dữ liệu khôi phục từ snapshot đã kiểm xong và chắc chắn không còn cần kho:

```bash
pg() { c exec -T -u postgres db pgbackrest --stanza=tms "$@"; }
pg stop
pg --force stanza-delete
pg start
```

Cuối cùng làm mục 3 (bản full ở bước 4), rồi xoá volume phụ và `$data.bo`.

## Khôi phục thử mỗi quý

Chạy `ops/restore-check` (xem `ops/restore-check/README.md`) trước khi vận hành chính thức và mỗi quý một lần, rồi ghi một dòng vào bảng. Chỉ ghi số đo được, không ước lượng.

| Ngày | Môi trường | Dung lượng CSDL | Tổng thời gian | Giao dịch mới nhất khôi phục được | Đạt RPO 15 phút / RTO 4 giờ | Ghi chú |
| --- | --- | --- | --- | --- | --- | --- |
| | | | | | | |
