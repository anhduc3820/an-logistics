# Kiểm thử tải k6 (P17-T04)

`tms-load.js`: 60 tài xế gửi lô sự kiện, 15 người dùng web, 30 xe gửi vị trí mỗi 15 giây (hai yêu cầu mỗi giây), trong 1 giờ. Ngưỡng: p95 < 300 ms, không lỗi HTTP, mọi `check` đúng.

Điều kiện chạy: máy staging cấu hình giống mức A (EC2 `t4g.medium`, tab 8), đã nạp dữ liệu một năm (`ops/seed/run.sh --days=365`), tạm đặt `TMS_SECURITY_LOGIN_RATE_LIMIT_PER_MINUTE=200` cho ứng dụng (đăng nhập giới hạn 20 lần/phút/IP, Đ-13) và khôi phục sau khi chạy xong. Ghi kết quả vào `docs/runbooks/kiem-thu-tai.md`.

```bash
k6 run -e BASE_URL=https://staging.example.vn -e PASSWORD='<mật khẩu demo>' ops/perf/k6/tms-load.js
k6 run -e DURATION=2m ... ops/perf/k6/tms-load.js   # chạy thử ngắn
```

Giới hạn đã biết: tài xế giả lập không có chuyến đang chạy nên ghi chủ yếu là `SHIFT_ENDED` và mẫu vị trí (bị `REJECTED` khi chưa có ca hoặc đồng ý, vẫn trả HTTP 200); đo tải đường ghi và đường đọc, không đo từng loại sự kiện nghiệp vụ.
