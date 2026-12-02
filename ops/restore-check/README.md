# Khôi phục thử

Dựng một máy EC2 tạm, khôi phục bản sao lưu pgBackRest mới nhất, chạy vài truy vấn kiểm, đo thời gian rồi huỷ máy. Tab 8 yêu cầu làm trước khi vận hành chính thức và mỗi quý một lần; quy trình khôi phục thật ở `docs/runbooks/restore.md`.

**Tốn tiền** (một t4g.medium và ổ 60 GB trong khoảng một giờ). Chỉ chủ dự án chạy, bằng quyền AWS của mình. Cần `bash` và AWS CLI: AWS CloudShell (sau khi `git clone` kho này) hoặc Git Bash trên máy. CloudShell đóng phiên khi không thao tác khoảng 20–30 phút và cắt ngang script: giữ tab hoạt động trong lúc chạy, nếu không máy tạm chạy tới lúc tự huỷ và mất báo cáo.

```bash
bash ops/restore-check/restore-check.sh --env staging --dry-run
bash ops/restore-check/restore-check.sh --env staging --yes
```

| Tuỳ chọn | Ý nghĩa | Mặc định |
| --- | --- | --- |
| `--env` | `staging` hoặc `prod` | bắt buộc |
| `--yes` | đồng ý tốn tiền | bắt buộc khi chạy thật |
| `--region` | vùng AWS | `ap-southeast-1` |
| `--db-tag` | tag ảnh `tms-postgres` | tag đẩy gần nhất |
| `--out` | thư mục ghi `restore-check-<ngày>.json` | thư mục hiện tại |

An toàn:

- Máy tạm dùng vai trò `tms-<env>-restore-check`: chỉ đọc kho sao lưu và kéo ảnh PostgreSQL, bị cấm đọc tham số SSM.
- `compose.override.yaml` tắt `archive_mode`, nên bản khôi phục thử không ghi WAL vào kho sao lưu thật.
- Máy không mang tag `env`, nên không bị quyền triển khai và lịch snapshot chạm tới.
- Script huỷ máy khi kết thúc, kể cả khi lỗi. Nếu máy chạy script mất kết nối, máy tạm tự huỷ sau 4 giờ. Sau mỗi lần chạy vẫn nên xem EC2 không còn máy `tms-<env>-restore-check`.

Báo cáo ghi thời gian từng bước, tổng so với RTO 4 giờ, và (trong đầu ra) thời điểm của giao dịch mới nhất khôi phục được để so với RPO 15 phút. Chép kết quả vào bảng cuối `docs/runbooks/restore.md`.
